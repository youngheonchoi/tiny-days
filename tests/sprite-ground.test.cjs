const { test } = require('node:test');
const assert = require('node:assert/strict');

test('transparent space beneath feet is removed, including sheets with faint export noise', async () => {
  const { bottomPadding } = await import('../src/game/sprite-ground.ts');
  const pixels = new Uint8ClampedArray(8 * 10 * 4);
  pixels[(6 * 8 + 3) * 4 + 3] = 255; // The last visible foot pixel.
  pixels[(9 * 8 + 1) * 4 + 3] = 1;
  assert.equal(bottomPadding(pixels, 8, 10), 3);
  pixels[(9 * 8 + 3) * 4 + 3] = 255;
  assert.equal(bottomPadding(pixels, 8, 10), 0);
});

test('one baseline per animation preserves raised feet without bouncing the entire sprite', async () => {
  const { clipBottomPadding, bottomPadding } = await import('../src/game/sprite-ground.ts');
  assert.equal(clipBottomPadding([5, 3, 4, 3], 48), 3);
  assert.equal(clipBottomPadding([48, 3, 4], 48), 3);
  assert.equal(clipBottomPadding([48, 48], 48), 0);
  assert.equal(bottomPadding(new Uint8ClampedArray(4 * 4 * 4), 4, 4), 4);
});
