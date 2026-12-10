// Run after npm run build. Hidden Electron windows, in-memory fixtures, no real accounts.
const {app, BrowserWindow, ipcMain, session, nativeImage} = require('electron');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const http = require('node:http');
const {adjustBounds} = require('../electron/farm-layout.cjs');
const root = path.resolve(__dirname, '..');
const output = path.join(root, 'output', 'qa', 'farm-viewport');
fs.mkdirSync(output, {recursive: true});
app.setPath('userData', path.join(output, 'electron-user-data'));
app.commandLine.appendSwitch('disable-gpu');
const now = new Date().toISOString();
const profile = {authenticated: true, nickname: '테스트', farmName: '테스트 농장', farmGrade: 'SPROUT'};
const image = nativeImage.createFromPath(path.join(root, 'src', 'assets', 'gift.png')).resize({width: 64, height: 64});
const sprite = {imageDataUrl: image.toDataURL(), imageWidth: 64, frameWidth: 64, frameHeight: 64, frameCount: 1, fps: 1};
const animals = Array.from({length: 40}, (_, i) => ({
    id: 'species', ownedAnimalId: `animal-${i}`, name: `동물 ${i}`, hasImage: true, active: true,
    fullness: 50, health: 100, intimacy: 0, bubble: 'HUNGER', nextPetAt: null,
    nextCheckAt: new Date(Date.now() + 3600000).toISOString(), serverTime: now, walkEndsAt: null,
}));
const placements = [{id: 'left', itemId: 'tree', position: .1, version: 1}, {id: 'right', itemId: 'tree', position: .9, version: 1}];
const decorations = () => ({placements, items: [{id: 'tree', name: '장식', active: true, hasImage: true, quantity: '3', placed: '2', available: '1', imageVersion: '1'}]});
const calls = [], unexpected = [], rendererErrors = [], windows = [];
let basketCollected = false;
const api = async (operation, payload = {}) => {
    calls.push({operation, payload});
    if (operation === 'floor') return {...sprite, imageDataUrl: null};
    if (operation === 'owned-animals') return animals;
    if (operation === 'owned-animal-image' || operation === 'decoration-image') return sprite;
    if (operation === 'decorations') return decorations();
    if (operation === 'move-decoration') {
        const entry = placements.find(p => p.id === payload.id);
        entry.position = Number(payload.position); entry.version++;
        return decorations();
    }
    if (operation === 'basket-collect') basketCollected = true;
    if (operation === 'basket-visit' || operation === 'basket-collect') return {
        serverTime: now, arrivalAt: basketCollected ? new Date(Date.now() + 3600000).toISOString() : now, first: true, baskets: [],
    };
    if (operation === 'friend-status') return {unread: false, gifts: [], serverTime: now, nextResetAt: new Date(Date.now() + 86400000).toISOString()};
    if (operation === 'friend-visit') return {
        memberId: 'friend', nickname: '친구', farmName: '테스트 농장', grade: 'SPROUT', floor: null,
        decorations: placements.map(p => ({...p, sprite})),
        animals: animals.map(state => ({state, sprite})), petted: false, serverTime: now,
    };
    if (operation === 'animal-care') return {animals, points: '0', message: ''};
    unexpected.push(operation);
    throw new Error('Unexpected fixture operation: ' + operation);
};
ipcMain.handle('auth:request', async (_event, op, payload) => {
    try {return {ok: true, data: await api(op, payload)};}
    catch (e) {return {ok: false, status: 409, message: e.message};}
});
ipcMain.handle('farm:profile', () => profile);
ipcMain.handle('farm:get-visit', () => null);
ipcMain.handle('farm:pending-decoration', () => null);
ipcMain.handle('farm:finish-decoration', () => null);
ipcMain.handle('farm:adjust-begin', (_event, mode) => {calls.push({operation:'adjust-begin',payload:{mode}}); return true;});
ipcMain.handle('farm:adjust-end', () => {calls.push({operation:'adjust-end'}); return true;});
ipcMain.handle('farm:nudge', (event, mode, delta) => {
    const win=BrowserWindow.fromWebContents(event.sender);
    win.setBounds(adjustBounds(win.getBounds(),{x:0,y:0,width:1600,height:900},mode,delta));
    calls.push({operation:'nudge',payload:{mode,delta}}); return true;
});
ipcMain.handle('farm:return-home', event => {event.sender.send('farm:visit-changed',null); return true;});
for (const channel of ['farm:click-through', 'farm:editing']) ipcMain.on(channel, () => {});
const server = http.createServer((req, res) => {
    const file = path.resolve(root, 'dist', '.' + new URL(req.url, 'http://localhost').pathname);
    const target = path.extname(file) ? file : path.join(root, 'dist', 'index.html');
    if (!target.startsWith(path.join(root, 'dist') + path.sep) || !fs.existsSync(target)) {res.writeHead(404); res.end(); return;}
    res.setHeader('Content-Type', ({'.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.png': 'image/png'})[path.extname(target)] || 'application/octet-stream');
    res.end(fs.readFileSync(target));
});
const evaluate = (win, code) => win.webContents.executeJavaScript(code, true);
async function until(win, code) {
    for (let i = 0; i < 120; i++) {
        if (await evaluate(win, code)) return;
        await new Promise(resolve => setTimeout(resolve, 50));
    }
    throw new Error('Renderer condition timed out: ' + code);
}
async function open(origin) {
    const win = new BrowserWindow({width: 1200, height: 128, show: false, frame: false,
        webPreferences: {preload: path.join(root, 'electron', 'preload.cjs'), contextIsolation: true, sandbox: true, offscreen: true, backgroundThrottling: false}});
    windows.push(win);
    win.webContents.on('console-message', event => {if (event.level === 'error') rendererErrors.push(event.message);});
    await win.loadURL(origin + '/?view=farm');
    await evaluate(win, "Object.defineProperty(document, 'hidden', {configurable: true, get: () => false}); document.dispatchEvent(new Event('visibilitychange'));");
    return win;
}
const metrics = `(() => {
    const viewport = document.querySelector('.farm-viewport');
    return {world: document.querySelector('.farm-world').clientWidth, viewport: viewport.clientWidth, offset: viewport.scrollLeft,
        animals: document.querySelectorAll('.farm-animal').length, animalWidth: document.querySelector('.farm-animal').offsetWidth,
        positions: [...document.querySelectorAll('.farm-decoration')].map(e => e.style.left)};
})()`;
app.whenReady().then(async () => {
    try {
        await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
        const origin = 'http://127.0.0.1:' + server.address().port;
        session.defaultSession.webRequest.onBeforeRequest((details, callback) => callback({cancel: !details.url.startsWith(origin) && !details.url.startsWith('data:') && !details.url.startsWith('blob:')}));
        const farm = await open(origin);
        await until(farm, "document.querySelectorAll('.farm-animal').length === 40 && document.querySelectorAll('.farm-decoration canvas').length === 2");
        const full = await evaluate(farm, metrics);
        assert.equal(full.world, 1200); assert.equal(full.viewport, 1200); assert.equal(full.animalWidth, 64);
        assert.equal(await evaluate(farm, "Boolean(document.querySelector('.farm-scroll'))"), false);
        farm.setSize(500, 128);
        await until(farm, "document.querySelector('.farm-viewport').clientWidth === 500 && Boolean(document.querySelector('.farm-scroll'))");
        const narrow = await evaluate(farm, metrics);
        assert.equal(narrow.world, 1200); assert.equal(narrow.animals, 40); assert.equal(narrow.animalWidth, 64);
        assert.deepEqual(narrow.positions, full.positions);
        const thumbRatio = await evaluate(farm, "(() => { const range=document.querySelector('.farm-scroll input'); return parseFloat(range.style.getPropertyValue('--farm-thumb-width')) / range.clientWidth; })()");
        assert.ok(Math.abs(thumbRatio - 500 / 1200) < .001);
        await evaluate(farm, "document.querySelector('.farm-scroll input').focus()");
        farm.webContents.sendInputEvent({type: 'keyDown', keyCode: 'End'});
        farm.webContents.sendInputEvent({type: 'keyUp', keyCode: 'End'});
        await until(farm, "document.querySelector('.farm-viewport').scrollLeft === 700");
        farm.webContents.sendInputEvent({type: 'keyDown', keyCode: 'Home'});
        farm.webContents.sendInputEvent({type: 'keyUp', keyCode: 'Home'});
        await until(farm, "document.querySelector('.farm-viewport').scrollLeft === 0");
        const drag = await evaluate(farm, "(() => {const input=document.querySelector('.farm-scroll input'),r=input.getBoundingClientRect(),thumb=parseFloat(input.style.getPropertyValue('--farm-thumb-width')); return {x:Math.round(r.left+thumb/2),y:Math.round(r.top+r.height/2),distance:Math.round((r.width-thumb)/2)};})()");
        farm.webContents.sendInputEvent({type:'mouseDown',button:'left',clickCount:1,x:drag.x,y:drag.y});
        farm.webContents.sendInputEvent({type:'mouseMove',x:drag.x+drag.distance,y:drag.y});
        farm.webContents.sendInputEvent({type:'mouseUp',button:'left',clickCount:1,x:drag.x+drag.distance,y:drag.y});
        await until(farm, "document.querySelector('.farm-viewport').scrollLeft > 330 && document.querySelector('.farm-viewport').scrollLeft < 370");
        await evaluate(farm, "document.querySelector('.farm-scroll input').focus()");
        farm.webContents.sendInputEvent({type:'keyDown',keyCode:'Home'});
        farm.webContents.sendInputEvent({type:'keyUp',keyCode:'Home'});
        await until(farm, "document.querySelector('.farm-viewport').scrollLeft === 0");
        await evaluate(farm, "document.querySelector('.farm-scroll').dispatchEvent(new WheelEvent('wheel', {bubbles:true,deltaY:150}))");
        await until(farm, "document.querySelector('.farm-viewport').scrollLeft === 150");
        await evaluate(farm, "document.querySelector('[aria-label=\"농장 오른쪽으로\"]').click(); document.querySelector('[aria-label=\"농장 오른쪽으로\"]').click();");
        await until(farm, "document.querySelector('.farm-viewport').scrollLeft === 700");
        const scrollWidth = await evaluate(farm, "document.querySelector('.farm-scroll').getBoundingClientRect().width");
        await evaluate(farm, "document.querySelector('.farm-basket-jump').click()");
        await until(farm, "(() => {const r=document.querySelector('.farm-gifts:not(.friend-gifts) .farm-gift').getBoundingClientRect();return r.left>=0 && r.right<=500;})()");
        assert.equal(await evaluate(farm, `(() => {const r=document.querySelector('.farm-gifts:not(.friend-gifts) .farm-gift').getBoundingClientRect();return r.left>=0 && r.right<=500;})()`), true);
        await evaluate(farm, "document.querySelector('.farm-gifts:not(.friend-gifts) .farm-gift').click()");
        await until(farm, "!document.querySelector('.farm-basket-jump')");
        assert.equal(await evaluate(farm, "document.querySelector('.farm-scroll').getBoundingClientRect().width"), scrollWidth);
        assert.equal(basketCollected, true);
        await evaluate(farm, "document.querySelector('.farm-menu-slot:first-child button').click()");
        await until(farm, "Boolean(document.querySelector('.farm-food-zone'))");
        // A screen click in a scrolled farm must land at the corresponding world coordinate.
        const expectedFood = await evaluate(farm, `(() => {
            const e = document.querySelector('.farm-food-zone'), r = e.getBoundingClientRect();
            e.dispatchEvent(new MouseEvent('click', {bubbles:true, clientX:250, clientY:65}));
            return (250-r.left)/r.width;
        })()`);
        await until(farm, "Boolean(document.querySelector('.farm-food-piece'))");
        const actualFood = await evaluate(farm, "parseFloat(document.querySelector('.farm-food-piece').style.left)/100");
        assert.ok(Math.abs(expectedFood - actualFood) < .000001);
        await evaluate(farm, "document.querySelector('.farm-menu-slot:first-child button').click(); document.querySelector('.farm-menu-slot:nth-child(2) button').click()");
        await until(farm, "document.querySelector('.farm-shell').dataset.decorating === 'true'");
        // Drag a visible decoration while scrolled. The server receives a world-relative ratio.
        const moved = await evaluate(farm, `(() => {
            const viewport=document.querySelector('.farm-viewport'); viewport.scrollLeft=700;
            const root=document.querySelector('.farm-decorations'), item=root.querySelectorAll('.farm-decoration')[1];
            root.setPointerCapture=()=>{};
            const r=item.getBoundingClientRect(), start=r.left+10, end=start-40;
            item.dispatchEvent(new PointerEvent('pointerdown',{bubbles:true,button:0,pointerId:1,clientX:start}));
            root.dispatchEvent(new PointerEvent('pointermove',{bubbles:true,pointerId:1,clientX:end}));
            root.dispatchEvent(new PointerEvent('pointerup',{bubbles:true,pointerId:1,clientX:end}));
            return .9-40/(1200-item.offsetWidth);
        })()`);
        await until(farm, "document.querySelector('.farm-shell').dataset.decorating === 'true' && !document.querySelector('.farm-menu-slot:nth-child(2) button').disabled");
        const mutation = calls.find(c => c.operation === 'move-decoration');
        // Browser layout rounds fractional pixel positions; tolerate less than .02px.
        assert.ok(mutation); assert.ok(Math.abs(Number(mutation.payload.position) - moved) < .00001, `Expected ${moved}, received ${mutation.payload.position}`);
        const help = await evaluate(farm, "(() => {const r=document.querySelector('.decoration-help').getBoundingClientRect();return {left:r.left,right:r.right};})()");
        assert.ok(help.left >= 0 && help.right <= 500);
        await evaluate(farm, "document.querySelector('.farm-menu-slot:nth-child(2) button').click()");
        fs.writeFileSync(path.join(output, '01-narrow.png'), (await farm.webContents.capturePage()).toPNG());
        farm.setSize(1200, 128);
        await until(farm, "document.querySelector('.farm-viewport').clientWidth === 1200 && !document.querySelector('.farm-scroll')");
        assert.equal((await evaluate(farm, metrics)).offset, 0);
        fs.writeFileSync(path.join(output, '02-full.png'), (await farm.webContents.capturePage()).toPNG());
        // Switch to a friend via the existing Electron visit event.
        farm.webContents.send('farm:visit-changed', 'friend');
        await until(farm, "document.querySelectorAll('.friend-farm .farm-animal').length === 40");
        const friendFull = await evaluate(farm, metrics);
        friendFull.positions.forEach((position, i) => assert.ok(Math.abs(parseFloat(position) - placements[i].position * (1200 - 38)) < .02));
        farm.setSize(500, 128);
        await until(farm, "document.querySelector('.farm-viewport').clientWidth === 500 && Boolean(document.querySelector('.farm-scroll'))");
        const friendNarrow = await evaluate(farm, metrics);
        assert.equal(friendNarrow.animals, 40); assert.equal(friendNarrow.animalWidth, 64);
        assert.deepEqual(friendNarrow.positions, friendFull.positions);
        assert.deepEqual(await evaluate(farm, "[...document.querySelectorAll('.friend-visit-menu button')].map(b=>b.textContent)"), ['내 농장으로']);
        assert.equal(await evaluate(farm, "document.querySelectorAll('.farm-resize, .farm-move').length"), 3);
        assert.equal(await evaluate(farm, "getComputedStyle(document.querySelector('.farm-scroll')).top"), '16px');
        assert.equal(await evaluate(farm, "getComputedStyle(document.querySelector('.friend-visit-menu')).right"), '16px');
        assert.equal(await evaluate(farm, "getComputedStyle(document.querySelector('.friend-visit-menu')).bottom"), '4px');
        farm.setPosition(100,100);
        for (const [selector,mode] of [['.farm-resize-left','left'],['.farm-resize-right','right'],['.farm-move','move']]) {
            const point=await evaluate(farm, `(() => {const r=document.querySelector('${selector}').getBoundingClientRect();return {x:Math.round(r.left+r.width/2),y:Math.round(r.top+r.height/2)};})()`);
            farm.webContents.sendInputEvent({type:'mouseDown',button:'left',clickCount:1,...point});
            await until(farm,"document.querySelector('.farm-shell').dataset.adjusting === 'true'");
            farm.webContents.sendInputEvent({type:'mouseUp',button:'left',clickCount:1,...point});
            await until(farm,"document.querySelector('.farm-shell').dataset.adjusting === 'false'");
            assert.ok(calls.some(c=>c.operation==='adjust-begin' && c.payload.mode===mode));
        }
        await evaluate(farm,"document.querySelector('.farm-resize-right').focus()");
        farm.webContents.sendInputEvent({type:'keyDown',keyCode:'Right'});
        farm.webContents.sendInputEvent({type:'keyUp',keyCode:'Right'});
        await until(farm,"document.querySelector('.farm-viewport').clientWidth === 510");
        assert.ok(calls.some(c=>c.operation==='nudge' && c.payload.mode==='right' && c.payload.delta===10));
        farm.setSize(500,128);
        await until(farm,"document.querySelector('.farm-viewport').clientWidth === 500");
        await evaluate(farm,"document.querySelector('.farm-scroll input').focus()");
        farm.webContents.sendInputEvent({type:'keyDown',keyCode:'End'});
        farm.webContents.sendInputEvent({type:'keyUp',keyCode:'End'});
        await until(farm,"document.querySelector('.farm-viewport').scrollLeft === 700");
        fs.writeFileSync(path.join(output, '03-friend.png'), (await farm.webContents.capturePage()).toPNG());
        await evaluate(farm,"document.querySelector('.friend-visit-menu button').click()");
        await until(farm,"!document.querySelector('.friend-farm') && document.querySelectorAll('.farm-animal').length === 40");
        assert.equal(await evaluate(farm,"document.querySelectorAll('.farm-resize, .farm-move').length"),3);
        assert.deepEqual(unexpected, []); assert.deepEqual(rendererErrors, []);
        console.log('Farm viewport smoke passed: 40 animals, fixed 1200px world, 500px window, scroll, basket jump/collection, food coordinates, decoration drag, restore and friend layout.');
        app.exit(0);
    } catch (e) {console.error(e); app.exit(1);}
}).finally(() => {for (const win of windows) if (!win.isDestroyed()) win.destroy(); server.close();});
