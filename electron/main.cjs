const { app, BrowserWindow, ipcMain, screen, Menu, protocol, net } = require('electron');
const path = require('node:path');
const { pathToFileURL } = require('node:url');
const fs = require('node:fs');
const { safeStorage, shell } = require('electron');
const { createClientAuth } = require('./client-auth.cjs');
const { createSystemTray } = require('./tray.cjs');
const { boundsForArea, adjustBounds, preferenceFromBounds, createLayoutStore } = require('./farm-layout.cjs');

protocol.registerSchemesAsPrivileged([{ scheme: 'tiny-days', privileges: { standard: true, secure: true, supportFetchAPI: true } }]);
let dashboard;
let farm;
let displayId;
let tray;
let isQuitting = false;
let layoutStore;
let adjustment;
let clientAuth;
const devURL = !app.isPackaged && process.env.VITE_DEV_SERVER_URL;
const webPreferences = {
  preload: path.join(__dirname, 'preload.cjs'),
  nodeIntegration: false,
  contextIsolation: true,
  sandbox: true,
};

function loadView(win, view) {
  const target = devURL ? `${devURL}/?view=${view}` : `tiny-days://app/index.html?view=${view}`;
  win.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
  win.webContents.on('will-navigate', (event, url) => { if (url !== target) event.preventDefault(); });
  win.loadURL(target).catch(console.error);
}

function farmDisplay() {
  const display = screen.getAllDisplays().find((item) => item.id === displayId) || screen.getPrimaryDisplay();
  displayId = display.id;
  return display;
}

function farmBounds() {
  const display = farmDisplay();
  return boundsForArea(display.workArea, layoutStore?.get(display.id));
}

function saveFarmLayout() {
  if (!farm || farm.isDestroyed()) return true;
  const display = farmDisplay();
  try { layoutStore.save(display.id, preferenceFromBounds(farm.getBounds(), display.workArea)); return true; }
  catch (error) { console.warn('농장 배치를 저장하지 못했습니다.'); return false; }
}

function endAdjustment() {
  if (!adjustment) return true;
  clearInterval(adjustment.timer);
  adjustment = null;
  const saved = saveFarmLayout();
  if (farm && !farm.isDestroyed()) farm.setIgnoreMouseEvents(true, { forward: true });
  return saved;
}

function beginAdjustment(mode) {
  if (!['move', 'left', 'right'].includes(mode) || !farm || farm.isDestroyed() || !farm.isVisible()) return false;
  endAdjustment();
  const start = farm.getBounds();
  const area = farmDisplay().workArea;
  const cursorX = screen.getCursorScreenPoint().x;
  farm.setIgnoreMouseEvents(false);
  const timer = setInterval(() => {
    if (!farm || farm.isDestroyed()) { endAdjustment(); return; }
    const next = adjustBounds(start, area, mode, screen.getCursorScreenPoint().x - cursorX);
    const current = farm.getBounds();
    if (current.x !== next.x || current.y !== next.y || current.width !== next.width) farm.setBounds(next);
  }, 16);
  adjustment = { timer };
  return true;
}

function hideFarm() { endAdjustment(); farm?.hide(); }

function openDashboard() {
  if (dashboard && !dashboard.isDestroyed()) { dashboard.show(); dashboard.focus(); return; }
  dashboard = new BrowserWindow({ width: 1120, height: 760, minWidth: 760, minHeight: 600, backgroundColor: '#f5f3eb', title: 'Tiny Days', autoHideMenuBar: true, webPreferences });
  loadView(dashboard, 'dashboard');
  dashboard.on('close', (event) => {
    if (!isQuitting && tray && !tray.isDestroyed()) { event.preventDefault(); dashboard.hide(); }
  });
  dashboard.on('closed', () => { dashboard = null; });
}

async function openFarm() {
  try { const profile = await clientAuth.state(); if (!profile.authenticated || !profile.farmName) { openDashboard(); return false; } }
  catch { openDashboard(); return false; }
  if (farm && !farm.isDestroyed()) { farm.showInactive(); return; }
  displayId = screen.getDisplayMatching(dashboard?.getBounds() || screen.getPrimaryDisplay().bounds).id;
  farm = new BrowserWindow({ ...farmBounds(), frame: false, transparent: true, resizable: false, hasShadow: false, alwaysOnTop: true, skipTaskbar: true, show: false, webPreferences: { ...webPreferences, backgroundThrottling: false } });
  farm.setIgnoreMouseEvents(true, { forward: true });
  loadView(farm, 'farm');
  farm.once('ready-to-show', () => farm?.showInactive());
  farm.on('blur', endAdjustment);
  farm.on('closed', () => { if (adjustment) clearInterval(adjustment.timer); adjustment = null; farm = null; });
}

function trusted(event, expected) {
  return expected && !expected.isDestroyed() && event.sender === expected.webContents && event.senderFrame === expected.webContents.mainFrame;
}

if (!app.requestSingleInstanceLock()) app.quit();
else {
  app.on('second-instance', openDashboard);
  app.whenReady().then(async () => {
    const dist = path.resolve(__dirname, '../dist');
    protocol.handle('tiny-days', (request) => {
      const url = new URL(request.url);
      const file = path.resolve(dist, `.${decodeURIComponent(url.pathname)}`);
      if (url.hostname !== 'app' || !file.startsWith(dist + path.sep) || !fs.existsSync(file)) return new Response('Not found', { status: 404 });
      return net.fetch(pathToFileURL(file).toString());
    });
    layoutStore = createLayoutStore(app.getPath('userData'));
    clientAuth = await createClientAuth({ directory: app.getPath('userData'), safeStorage, openExternal: url => shell.openExternal(url), onProfile: profile => { if (!profile.authenticated || !profile.farmName) hideFarm(); } });
    const sessionCheck = setInterval(() => { if (farm?.isVisible()) clientAuth.state().catch(() => {}); }, 60000);
    app.once('before-quit', () => clearInterval(sessionCheck));
    Menu.setApplicationMenu(null);
    tray = createSystemTray({ openDashboard, openFarm, hideFarm, quit: () => app.quit() });
    ipcMain.handle('auth:request', async (event, operation, payload) => {
      if (!trusted(event, dashboard)) return { ok: false, message: '허용되지 않은 요청입니다.' };
      try { return { ok: true, data: await clientAuth.handle(operation, payload || {}) }; }
      catch (error) { return { ok: false, status: Number(error.status) || 0, message: error.message || '요청에 실패했습니다.' }; }
    });
    ipcMain.handle('farm:name', event => trusted(event, farm) ? clientAuth.getProfile().farmName || '작은 농장' : '');
    ipcMain.handle('app:quit', (event) => { if (trusted(event, dashboard) || trusted(event, farm)) app.quit(); });
    ipcMain.handle('farm:adjust-begin', (event, mode) => trusted(event, farm) && beginAdjustment(mode));
    ipcMain.handle('farm:adjust-end', (event) => trusted(event, farm) && endAdjustment());
    ipcMain.handle('farm:nudge', (event, mode, delta) => {
      if (!trusted(event, farm) || !['move', 'left', 'right'].includes(mode) || !Number.isInteger(delta) || Math.abs(delta) > 40) return false;
      endAdjustment();
      farm.setBounds(adjustBounds(farm.getBounds(), farmDisplay().workArea, mode, delta));
      return saveFarmLayout();
    });
    ipcMain.handle('farm:open', (event) => { if (trusted(event, dashboard)) return openFarm(); });
    ipcMain.handle('farm:hide', (event) => { if (trusted(event, dashboard) || trusted(event, farm)) { hideFarm(); } });
    ipcMain.handle('dashboard:open', (event) => { if (trusted(event, farm)) openDashboard(); });
    ipcMain.on('farm:click-through', (event, ignore) => { if (trusted(event, farm) && typeof ignore === 'boolean' && !(adjustment && ignore)) farm.setIgnoreMouseEvents(ignore, { forward: true }); });
    const reposition = () => { endAdjustment(); if (farm && !farm.isDestroyed()) farm.setBounds(farmBounds()); };
    screen.on('display-metrics-changed', reposition);
    screen.on('display-removed', reposition);
    screen.on('display-added', reposition);
    openDashboard();
    app.on('activate', openDashboard);
  });
  app.on('before-quit', () => { isQuitting = true; endAdjustment(); });
  app.on('will-quit', () => { tray?.destroy(); });
  app.on('window-all-closed', () => { if (!tray || tray.isDestroyed()) app.quit(); });
}
