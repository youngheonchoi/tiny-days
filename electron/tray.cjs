const { Tray, Menu, nativeImage } = require('electron');

function createTrayIcon() {
  const size = 32;
  const pixels = Buffer.alloc(size * size * 4);
  const paint = (x, y, r, g, b) => {
    const offset = (y * size + x) * 4;
    pixels[offset] = b; pixels[offset + 1] = g; pixels[offset + 2] = r; pixels[offset + 3] = 255;
  };
  for (let y = 0; y < size; y++) for (let x = 0; x < size; x++) {
    if ((x - 16) ** 2 + (y - 16) ** 2 <= 225) paint(x, y, 82, 107, 66);
    if ((x - 9) ** 2 + (y - 8) ** 2 <= 25 || (x - 23) ** 2 + (y - 8) ** 2 <= 25) paint(x, y, 142, 105, 75);
    if ((x - 9) ** 2 + (y - 8) ** 2 <= 9 || (x - 23) ** 2 + (y - 8) ** 2 <= 9) paint(x, y, 207, 172, 135);
    if ((x - 16) ** 2 / 100 + (y - 18) ** 2 / 100 <= 1) paint(x, y, 175, 137, 94);
    if ((x - 16) ** 2 / 36 + (y - 22) ** 2 / 20 <= 1) paint(x, y, 221, 194, 156);
    if ((x - 12) ** 2 + (y - 16) ** 2 <= 2 || (x - 21) ** 2 + (y - 16) ** 2 <= 2) paint(x, y, 48, 42, 37);
    if ((x - 16) ** 2 / 4 + (y - 21) ** 2 / 2 <= 1) paint(x, y, 71, 54, 42);
    if (y === 25 && x >= 14 && x <= 19) paint(x, y, 101, 71, 51);
  }
  return nativeImage.createFromBitmap(pixels, { width: size, height: size, scaleFactor: 1 });
}

function createSystemTray({ openDashboard, openFarm, hideFarm, quit }) {
  const tray = new Tray(createTrayIcon());
  tray.setToolTip('Tiny Days — 나의 바탕화면 농장');
  tray.setContextMenu(Menu.buildFromTemplate([
    { id: 'dashboard', label: '대시보드 열기', click: openDashboard },
    { id: 'farm-show', label: '농장 표시', click: openFarm },
    { id: 'farm-hide', label: '농장 숨기기', click: hideFarm },
    { type: 'separator' },
    { id: 'quit', label: '종료', click: quit },
  ]));
  tray.on('double-click', openDashboard);
  return tray;
}

module.exports = { createSystemTray };
