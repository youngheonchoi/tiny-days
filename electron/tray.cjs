const {Tray, Menu, nativeImage} = require('electron');
const path = require('node:path');

function createTrayIcon() {
    return nativeImage.createFromPath(path.join(__dirname, 'assets/tray.png')).resize({width: 32, height: 32});
}

function createSystemTray({openDashboard, openFarm, hideFarm, quit}) {
    const tray = new Tray(createTrayIcon());
    tray.setToolTip('Tiny Days — 나의 바탕화면 농장');
    tray.setContextMenu(Menu.buildFromTemplate([
        {id: 'dashboard', label: '대시보드 열기', click: openDashboard},
        {id: 'farm-show', label: '농장 표시', click: openFarm},
        {id: 'farm-hide', label: '농장 숨기기', click: hideFarm},
        {type: 'separator'},
        {id: 'quit', label: '종료', click: quit},
    ]));
    tray.on('double-click', openDashboard);
    return tray;
}

module.exports = {createSystemTray};
