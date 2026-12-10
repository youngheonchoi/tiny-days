const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { boundsForArea, adjustBounds, preferenceFromBounds, createLayoutStore } = require('../electron/farm-layout.cjs');
const area = { x: 0, y: 0, width: 1920, height: 1032 };
const initial = { x: 710, y: 904, width: 500, height: 128 };

test('first launch shows the centered 1200px farm and saved widths retain the 500px minimum', () => {
  assert.deepEqual(boundsForArea(area), {...initial, x: 360, width: 1200});
  assert.equal(boundsForArea(area, { widthRatio: 0.1, positionRatio: 1 }).width, 500);
});
test('horizontal movement clamps to both display edges and pins vertical bounds', () => {
  assert.deepEqual(adjustBounds({ ...initial, y: 100, height: 80 }, area, 'move', 140), { ...initial, x: 850 });
  assert.equal(adjustBounds(initial, area, 'move', -10000).x, 0);
  assert.equal(adjustBounds(initial, area, 'move', 10000).x, 1420);
});
test('left resize keeps the right edge fixed and enforces minimum width', () => {
  assert.deepEqual(adjustBounds(initial, area, 'left', -120), { ...initial, x: 590, width: 620 });
  assert.deepEqual(adjustBounds(initial, area, 'left', 10000), { ...initial, x: 710, width: 500 });
  assert.deepEqual(adjustBounds(initial, area, 'left', -10000), { ...initial, x: 10, width: 1200 });
});
test('right resize keeps the left edge fixed and stops at the display edge', () => {
  assert.deepEqual(adjustBounds(initial, area, 'right', 100), { ...initial, width: 600 });
  assert.deepEqual(adjustBounds(initial, area, 'right', -10000), { ...initial, width: 500 });
  assert.deepEqual(adjustBounds(initial, area, 'right', 10000), { ...initial, width: 1200 });
});
test('secondary displays with negative coordinates stay contained', () => {
  const secondary = { x: -1920, y: -300, width: 1920, height: 1032 };
  const start = boundsForArea(secondary, {widthRatio: 0.25, positionRatio: 0.5});
  assert.deepEqual(start, { x: -1210, y: 604, width: 500, height: 128 });
  assert.equal(adjustBounds(start, secondary, 'move', -5000).x, -1920);
  assert.equal(adjustBounds(start, secondary, 'move', 5000).x, -500);
});

test('old wide preferences and laptop displays fit within the fixed world and available work area', () => {
  assert.equal(boundsForArea(area, {widthRatio: 1, positionRatio: 1}).width, 1200);
  assert.deepEqual(boundsForArea({x: 0, y: 0, width: 1024, height: 768}), {x: 0, y: 640, width: 1024, height: 128});
  const nearRight = {...initial, x: 1300};
  assert.equal(adjustBounds(nearRight, area, 'right', 10000).width, 620);
});
test('saved ratios adapt to resolution changes without scaling animals or overflowing tiny displays', () => {
  const preference = preferenceFromBounds({ ...initial, x: 960 }, area);
  assert.deepEqual(boundsForArea({ x: 0, y: 0, width: 1280, height: 720 }, preference), { x: 527, y: 592, width: 500, height: 128 });
  assert.deepEqual(boundsForArea({ x: 10, y: 20, width: 100, height: 90 }), { x: 10, y: 20, width: 100, height: 90 });
});
test('layout is saved per display, restored by a new store, and tolerates invalid files', () => {
  const directory = fs.mkdtempSync(path.join(os.tmpdir(), 'tiny-days-layout-'));
  try {
    const store = createLayoutStore(directory);
    store.save(1, { widthRatio: 0.4, positionRatio: 0.2 });
    store.save(-2, { widthRatio: 0.5, positionRatio: 0.8 });
    const restored = createLayoutStore(directory);
    assert.deepEqual(restored.get(1), { widthRatio: 0.4, positionRatio: 0.2 });
    assert.deepEqual(restored.get(-2), { widthRatio: 0.5, positionRatio: 0.8 });
    assert.throws(() => store.save(1, { widthRatio: 2, positionRatio: NaN }));
    fs.writeFileSync(path.join(directory, 'farm-layout.json'), '{invalid json');
    assert.equal(createLayoutStore(directory).get(1), undefined);
  } finally {
    fs.unlinkSync(path.join(directory, 'farm-layout.json'));
    fs.rmdirSync(directory);
  }
});
