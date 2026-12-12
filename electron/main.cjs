const {app, BrowserWindow, ipcMain, screen, Menu, protocol, net} = require('electron');
const path = require('node:path');
const {pathToFileURL} = require('node:url');
const fs = require('node:fs');
const {safeStorage, shell} = require('electron');
const {createClientAuth} = require('./client-auth.cjs');
const {resolveClientApiBaseURL} = require('./runtime-config.cjs');
const {createSystemTray} = require('./tray.cjs');
const {boundsForArea, adjustBounds, preferenceFromBounds, createLayoutStore} = require('./farm-layout.cjs');

protocol.registerSchemesAsPrivileged([{
    scheme: 'tiny-days',
    privileges: {standard: true, secure: true, supportFetchAPI: true}
}]);
let dashboard;
let dashboardOpacity = 100;
let farm;
let displayId;
let tray;
let isQuitting = false;
let layoutStore;
let adjustment;
let clientAuth;
let decorationToPlace = null;
let farmEditing = false;
let visitingFriend = null;
let pendingFriendMenu = false;
if (process.platform === 'win32') app.setAppUserModelId('com.tinydays.desktop');
const devURL = !app.isPackaged && process.env.VITE_DEV_SERVER_URL;
const webPreferences = {
    preload: path.join(__dirname, 'preload.cjs'),
    nodeIntegration: false,
    contextIsolation: true,
    sandbox: true,
};

function loadView(win, view) {
    const target = devURL ? `${devURL}/?view=${view}` : `tiny-days://app/index.html?view=${view}`;
    win.webContents.setWindowOpenHandler(({url}) => {
        // Only the fixed weather attribution page may open in the default browser.
        if (view === 'dashboard' && url === 'https://www.data.go.kr/data/15084084/openapi.do') {
            shell.openExternal(url).catch(() => console.warn('날씨 자료 출처 페이지를 열지 못했습니다.'));
        }
        return {action: 'deny'};
    });
    win.webContents.on('will-navigate', (event, url) => {
        if (url !== target) event.preventDefault();
    });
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
    try {
        layoutStore.save(display.id, preferenceFromBounds(farm.getBounds(), display.workArea));
        return true;
    } catch (error) {
        console.warn('농장 배치를 저장하지 못했습니다.');
        return false;
    }
}

function endAdjustment() {
    if (!adjustment) return true;
    clearInterval(adjustment.timer);
    adjustment = null;
    const saved = saveFarmLayout();
    if (farm && !farm.isDestroyed()) farm.setIgnoreMouseEvents(!farmEditing, {forward: true});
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
        if (!farm || farm.isDestroyed()) {
            endAdjustment();
            return;
        }
        const next = adjustBounds(start, area, mode, screen.getCursorScreenPoint().x - cursorX);
        const current = farm.getBounds();
        if (current.x !== next.x || current.y !== next.y || current.width !== next.width) farm.setBounds(next);
    }, 16);
    adjustment = {timer};
    return true;
}

function hideFarm() {
    endAdjustment();
    farm?.hide();
}

function openDashboard() {
    if (dashboard && !dashboard.isDestroyed()) {
        dashboard.show();
        dashboard.focus();
        return;
    }
    dashboard = new BrowserWindow({
        width: 1220,
        height: 860,
        resizable: false,
        maximizable: false,
        fullscreenable: false,
        backgroundColor: '#f5f3eb',
        title: 'Tiny Days',
        icon: path.join(__dirname, 'assets/app.ico'),
        autoHideMenuBar: true,
        webPreferences
    });
    loadView(dashboard, 'dashboard');
    dashboard.setOpacity(0.1 + dashboardOpacity * 0.009);
    dashboard.on('close', (event) => {
        if (!isQuitting && tray && !tray.isDestroyed()) {
            event.preventDefault();
            dashboard.hide();
        }
    });
    dashboard.on('closed', () => {
        dashboard = null;
    });
}

async function openFarm() {
    try {
        const profile = await clientAuth.state();
        if (!profile.authenticated || !profile.farmName) {
            openDashboard();
            return false;
        }
    } catch {
        openDashboard();
        return false;
    }
    if (farm && !farm.isDestroyed()) {
        farm.showInactive();
        farm.webContents.send('farm:floor-changed');
        farm.webContents.send('farm:decorations-changed');
        farm.webContents.send('farm:animals-changed');
        return;
    }
    displayId = screen.getDisplayMatching(dashboard?.getBounds() || screen.getPrimaryDisplay().bounds).id;
    farm = new BrowserWindow({
        ...farmBounds(),
        frame: false,
        transparent: true,
        resizable: false,
        hasShadow: false,
        alwaysOnTop: true,
        skipTaskbar: true,
        show: false,
        webPreferences: {...webPreferences, backgroundThrottling: false}
    });
    farm.setIgnoreMouseEvents(true, {forward: true});
    loadView(farm, 'farm');
    farm.once('ready-to-show', () => farm?.showInactive());
    farm.on('blur', endAdjustment);
    farm.on('closed', () => {
        if (adjustment) clearInterval(adjustment.timer);
        adjustment = null;
        farm = null;
        farmEditing = false;
        decorationToPlace = null;
    });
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
            if (url.hostname !== 'app' || !file.startsWith(dist + path.sep) || !fs.existsSync(file)) return new Response('Not found', {status: 404});
            return net.fetch(pathToFileURL(file).toString());
        });
        layoutStore = createLayoutStore(app.getPath('userData'));
        clientAuth = await createClientAuth({
            baseURL: resolveClientApiBaseURL(app.isPackaged),
            directory: app.getPath('userData'),
            safeStorage,
            openExternal: url => shell.openExternal(url),
            onProfile: profile => {
                if (dashboard && !dashboard.isDestroyed()) dashboard.webContents.send('auth:profile-changed', profile);
                if (farm && !farm.isDestroyed()) farm.webContents.send('auth:profile-changed', profile);
                if (!profile.authenticated || !profile.farmName) {
                    hideFarm();
                    decorationToPlace = null;
                    farmEditing = false;
                    if (farm && !farm.isDestroyed()) farm.close();
                }
            }
        });
        Menu.setApplicationMenu(null);
        ipcMain.handle('dashboard:opacity', event => trusted(event, dashboard) ? dashboardOpacity : null);
        ipcMain.on('dashboard:set-opacity', (event, value) => {
            if (!trusted(event, dashboard) || !Number.isInteger(value) || value < 0 || value > 100) return;
            dashboardOpacity = value;
            // Keep the whole native window visible and usable even at the slider's minimum.
            dashboard.setOpacity(0.1 + value * 0.009);
        });
        tray = createSystemTray({openDashboard, openFarm, hideFarm, quit: () => app.quit()});
        ipcMain.handle('auth:request', async (event, operation, payload) => {
            if (!trusted(event, dashboard) && !(['friend-status', 'friend-collect', 'friend-visit', 'friend-pet', 'basket-visit', 'basket-collect', 'basket-open', 'gift-visit', 'gift-collect', 'floor', 'tiles', 'decorations', 'decoration-image', 'place-decoration', 'move-decoration', 'remove-decoration', 'owned-animals', 'owned-animal-image', 'animal-care', 'care-item-image', 'care-shop', 'buy-care-item'].includes(operation) && trusted(event, farm))) return {
                ok: false,
                message: '허용되지 않은 요청입니다.'
            };
            try {
                const data = await clientAuth.handle(operation, payload || {});
                if (['friend-greet', 'friend-send', 'friend-collect', 'friend-pet', 'redeem-coupon', 'walk-start', 'walk-return', 'animal-care', 'buy-care-item', 'basket-collect', 'basket-open'].includes(operation)) {
                    for (const target of [farm, dashboard]) if (target && !target.isDestroyed()) {
                        // Farm feeding applies the returned animal snapshot directly.
                        if (operation === 'animal-care' && payload?.action === 'feed'
                                && target === farm && event.sender === target.webContents) continue;
                        target.webContents.send('farm:animals-changed');
                        target.webContents.send('inventory:changed');
                    }
                }
                if (['adopt-animal', 'adopt-shelter-intake', 'name-animal', 'release-animal'].includes(operation) && farm && !farm.isDestroyed()) farm.webContents.send('farm:animals-changed');
                if (operation === 'equip-tile' && farm && !farm.isDestroyed()) farm.webContents.send('farm:floor-changed');
                if (['place-decoration', 'move-decoration', 'remove-decoration'].includes(operation)) {
                    if (farm && !farm.isDestroyed()) farm.webContents.send('farm:decorations-changed');
                    if (dashboard && !dashboard.isDestroyed()) dashboard.webContents.send('inventory:changed');
                }
                if (operation === 'logout' || operation === 'withdraw-account') {
                    visitingFriend = null;
                    decorationToPlace = null;
                    farmEditing = false;
                    if (farm && !farm.isDestroyed()) farm.close();
                }
                return {ok: true, data};
            } catch (error) {
                return {ok: false, status: Number(error.status) || 0, message: error.message || '요청에 실패했습니다.'};
            }
        });
        ipcMain.handle('farm:place-decoration', async (event, id) => {
            if (!trusted(event, dashboard) || typeof id !== 'string' || !/^[a-f0-9-]{36}$/i.test(id)) return false;
            const state = await clientAuth.handle('decorations');
            const item = state.items.find(item => item.id === id && item.active && item.hasImage && BigInt(item.available) > 0n);
            if (!item) return false;
            visitingFriend = null;
            farm?.webContents.send('farm:visit-changed', null);
            if (await openFarm() === false || !farm || farm.isDestroyed()) return false;
            decorationToPlace = id;
            farm.webContents.send('farm:decoration-placement');
            farm.show();
            farm.focus();
            return true;
        });
        ipcMain.handle('farm:pending-decoration', event => trusted(event, farm) ? decorationToPlace : null);
        ipcMain.handle('farm:finish-decoration', event => {
            if (trusted(event, farm)) decorationToPlace = null;
        });
        ipcMain.on('farm:editing', (event, editing) => {
            if (!trusted(event, farm) || typeof editing !== 'boolean') return;
            farmEditing = editing;
            if (!adjustment) farm.setIgnoreMouseEvents(!editing, {forward: true});
        });
        ipcMain.handle('farm:profile', event => trusted(event, farm) ? clientAuth.getProfile() : null);
        ipcMain.handle('farm:name', event => trusted(event, farm) ? clientAuth.getProfile().farmName || '작은 농장' : '');
        ipcMain.handle('app:quit', (event) => {
            if (trusted(event, dashboard) || trusted(event, farm)) app.quit();
        });
        ipcMain.handle('farm:adjust-begin', (event, mode) => trusted(event, farm) && beginAdjustment(mode));
        ipcMain.handle('farm:adjust-end', (event) => trusted(event, farm) && endAdjustment());
        ipcMain.handle('farm:nudge', (event, mode, delta) => {
            if (!trusted(event, farm) || !['move', 'left', 'right'].includes(mode) || !Number.isInteger(delta) || Math.abs(delta) > 40) return false;
            endAdjustment();
            farm.setBounds(adjustBounds(farm.getBounds(), farmDisplay().workArea, mode, delta));
            return saveFarmLayout();
        });
        ipcMain.handle('farm:open', (event) => {
            if (trusted(event, dashboard)) {
                visitingFriend = null;
                farm?.webContents.send('farm:visit-changed', null);
                return openFarm();
            }
        });
        ipcMain.handle('farm:visit', async (event, id) => {
            if (!trusted(event, dashboard)) return false;
            await clientAuth.handle('friend-visit', {id});
            visitingFriend = id;
            decorationToPlace = null;
            farmEditing = false;
            if (await openFarm() === false) { visitingFriend = null; return false; }
            farm?.webContents.send('farm:visit-changed', id);
            return true;
        });
        ipcMain.handle('farm:get-visit', event => trusted(event, farm) ? visitingFriend : null);
        ipcMain.handle('farm:return-home', event => {
            if (!trusted(event, farm)) return;
            visitingFriend = null;
            farm.webContents.send('farm:visit-changed', null);
        });
        ipcMain.handle('dashboard:friends', async event => {
            if (!trusted(event, farm)) return;
            pendingFriendMenu = true;
            await openDashboard();
            dashboard?.webContents.send('dashboard:friends');
        });
        ipcMain.handle('dashboard:pending-friends', event => {
            if (!trusted(event, dashboard)) return false;
            const pending = pendingFriendMenu;
            pendingFriendMenu = false;
            return pending;
        });
        ipcMain.handle('farm:hide', (event) => {
            if (trusted(event, dashboard) || trusted(event, farm)) {
                hideFarm();
            }
        });
        ipcMain.handle('dashboard:open', (event) => {
            if (trusted(event, farm)) openDashboard();
        });
        ipcMain.on('farm:click-through', (event, ignore) => {
            if (trusted(event, farm) && typeof ignore === 'boolean' && !((adjustment || farmEditing) && ignore)) farm.setIgnoreMouseEvents(ignore, {forward: true});
        });
        const reposition = () => {
            endAdjustment();
            if (farm && !farm.isDestroyed()) farm.setBounds(farmBounds());
        };
        screen.on('display-metrics-changed', reposition);
        screen.on('display-removed', reposition);
        screen.on('display-added', reposition);
        openDashboard();
        app.on('activate', openDashboard);
    });
    app.on('before-quit', () => {
        isQuitting = true;
        endAdjustment();
    });
    app.on('will-quit', () => {
        tray?.destroy();
    });
    app.on('window-all-closed', () => {
        if (!tray || tray.isDestroyed()) app.quit();
    });
}
