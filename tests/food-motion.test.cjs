const { test } = require('node:test');
const assert = require('node:assert/strict');

test('only hungry animals pursue landed food, each animal and food get one assignment', async () => {
  const { assignFood } = await import('../src/game/food-motion.ts');
  const animals = [{ id: 'full', x: 40, fullness: 100 }, { id: 'a', x: 20, fullness: 95 }, { id: 'b', x: 180, fullness: 0 }];
  const food = [{ id: 'left', x: 40, landed: true }, { id: 'right', x: 160, landed: true }, { id: 'falling', x: 20, landed: false }];
  assert.deepEqual(assignFood(animals, food), { a: 'left', b: 'right' });
  assert.deepEqual(assignFood(animals, [food[0]]), { a: 'left' });
  assert.deepEqual(assignFood(animals, []), {});
});

test('pursuits remain stable, then release eaten food and animals whose fullness reached 100', async () => {
  const { assignFood } = await import('../src/game/food-motion.ts');
  const animals = [{ id: 'a', x: 140, fullness: 50 }, { id: 'b', x: 20, fullness: 50 }];
  const food = [{ id: 'left', x: 20, landed: true }, { id: 'right', x: 160, landed: true }];
  assert.deepEqual(assignFood(animals, food, { a: 'left', b: 'right' }), { a: 'left', b: 'right' });
  assert.deepEqual(assignFood([{ ...animals[0], fullness: 100 }, animals[1]], [food[1]], { a: 'left', b: 'right' }), { b: 'right' });
});

test('food approach uses walking speed, stops on contact and clamps targets after resizing', async () => {
  const { createMotion, approachFood } = await import('../src/game/animal-motion.ts');
  const state = createMotion(40, 200, () => 0.5); state.speed = 20;
  assert.equal(approachFood(state, 80, 1000, 200), false);
  assert.equal(state.x, 60); assert.equal(state.action, 'WALK_RIGHT');
  assert.equal(approachFood(state, 80, 1000, 200), true); assert.equal(state.x, 80);
  approachFood(state, -50, 1000, 50); assert.equal(state.x, 30); assert.equal(state.action, 'WALK_LEFT');
  assert.equal(approachFood(state, -50, 5000, 50), true); assert.equal(state.x, 0);
  assert.equal(approachFood(state, 100, 5000, 50), true); assert.equal(state.x, 50);
});

test('built-in food lands after 600ms and expires 30 seconds after creation', async () => {
  const { createFoodDrop, activeFoodDrops, assignFood } = await import('../src/game/food-motion.ts');
  const drop = createFoodDrop('dot', 0.25, 0.4, 1000);
  assert.equal(drop.position, 0.25); assert.equal(drop.startY, 0.4);
  assert.equal(drop.landedAt, 1600); assert.equal(drop.expiresAt, 31000);
  assert.deepEqual(activeFoodDrops([drop], 30999), [drop]);
  assert.deepEqual(activeFoodDrops([drop], 31000), []);
  assert.deepEqual(activeFoodDrops([drop], 120000), []);
  const hungry = [{ id: 'hungry', x: 25, fullness: 99 }];
  const candidates = now => activeFoodDrops([drop], now).map(d => ({ id: d.id, x: d.position * 100, landed: now >= d.landedAt }));
  assert.deepEqual(assignFood(hungry, candidates(1599)), {});
  assert.deepEqual(assignFood(hungry, candidates(1600)), { hungry: 'dot' });
  assert.deepEqual(assignFood(hungry, candidates(31000), { hungry: 'dot' }), {});
});
