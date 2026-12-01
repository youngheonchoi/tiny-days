const { test } = require('node:test');
const assert = require('node:assert/strict');

const load = () => import('../src/game/animal-motion.ts');
const clips = {
  WALK_LEFT: { startFrame: 24, frameCount: 8, fps: 8, loop: true },
  WALK_RIGHT: { startFrame: 32, frameCount: 8, fps: 8, loop: true },
  EAT_LEFT: { startFrame: 8, frameCount: 6, fps: 8, loop: false },
  EAT_RIGHT: { startFrame: 16, frameCount: 6, fps: 8, loop: false },
};

test('animals continuously choose new distances, turn around and stay inside resized farm bounds', async () => {
  const { createMotion, advance } = await load();
  let sample = 0;
  const random = () => (sample++ % 5) / 5;
  const state = createMotion(120, 300, random);
  const actions = new Set(), distances = new Set();
  for (let step = 0; step < 10000; step++) {
    const before = state.target;
    advance(state, 50, 300, clips, random);
    actions.add(state.action);
    if (state.target !== before) distances.add(Math.round(Math.abs(state.target - state.x)));
    assert.ok(state.x >= 0 && state.x <= 300);
  }
  assert.deepEqual([...actions].sort(), ['WALK_LEFT', 'WALK_RIGHT']);
  assert.ok(distances.size > 2);
  advance(state, 50, 10, clips, random);
  assert.ok(state.x >= 0 && state.x <= 10);
  advance(state, 50, 0, clips, random);
  assert.equal(state.x, 0);
});

test('clicking eats once in the walking direction, holds position and resumes the remaining walk', async () => {
  const { createMotion, advance, eat } = await load();
  for (const [random, direction] of [[() => 0.8, 'RIGHT'], [() => 0.2, 'LEFT']]) {
    const state = createMotion(100, 300, random);
    advance(state, 100, 300, clips, random);
    const x = state.x, target = state.target;
    eat(state);
    assert.equal(state.action, `EAT_${direction}`);
    advance(state, 500, 300, clips, random);
    assert.equal(state.x, x);
    eat(state); // Repeated clicks must not restart the one-shot animation.
    assert.equal(state.elapsed, 500);
    advance(state, 249, 300, clips, random);
    assert.equal(state.action, `EAT_${direction}`);
    advance(state, 1, 300, clips, random);
    assert.equal(state.action, `WALK_${direction}`);
    assert.equal(state.target, target);
    advance(state, 100, 300, clips, random);
    assert.ok(direction === 'RIGHT' ? state.x > x : state.x < x);
  }
});

test('sprite frames respect the JSON row offset, FPS, loop and final eating frame', async () => {
  const { animationFrame } = await load();
  assert.equal(animationFrame(clips.WALK_RIGHT, 0), 32);
  assert.equal(animationFrame(clips.WALK_RIGHT, 875), 39);
  assert.equal(animationFrame(clips.WALK_RIGHT, 1000), 32);
  assert.equal(animationFrame(clips.EAT_LEFT, 625), 13);
  assert.equal(animationFrame(clips.EAT_LEFT, 4000), 13);
});
