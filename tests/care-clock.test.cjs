const {test} = require('node:test');
const assert = require('node:assert/strict');
const base = {
    fullness: 100, health: 100, intimacy: 100, canGrow: true, bubble: 'GROW',
    serverTime: '2026-12-07T22:30:00Z', nextCheckAt: '2026-12-07T23:30:00Z', nextPetAt: '2026-12-07T23:00:00Z',
};
const at = async (animal, time) => (await import('../src/api/care-clock.ts')).animalAt(animal, Date.parse(time));

test('walking snapshots suppress farm interactions and await authoritative return stats', async () => {
    const walking = {...base, fullness: 30, intimacy: 99, walkEndsAt: '2026-12-07T23:30:00Z'};
    for (const time of ['2026-12-07T23:29:59Z', '2026-12-08T01:00:00Z']) {
        const state = await at(walking, time);
        assert.equal(state.fullness, 30);
        assert.equal(state.intimacy, 99);
        assert.equal(state.canGrow, false);
        assert.equal(state.bubble, null);
        assert.equal(state.walkEndsAt, walking.walkEndsAt);
    }
    const returned = {...walking, walkEndsAt: null, fullness: 0, intimacy: 100,
        serverTime: '2026-12-07T23:30:00Z', nextCheckAt: '2026-12-08T00:30:00Z'};
    assert.equal((await at(returned, '2026-12-08T00:00:00Z')).health, 80);
});

test('pet cooldown and hunger change at their exact boundaries without mutating the server snapshot', async () => {
    assert.equal((await at(base, '2026-12-07T22:59:59Z')).bubble, 'GROW');
    assert.equal((await at(base, '2026-12-07T23:00:00Z')).bubble, 'PET');
    const hungry = await at(base, '2026-12-07T23:30:00Z');
    assert.equal(hungry.fullness, 95);
    assert.equal(hungry.bubble, 'HUNGER');
    assert.equal(hungry.canGrow, false);
    assert.equal(base.fullness, 100);
});

test('Korea 09:00 checks apply hunger before health and only lower intimacy on following days', async () => {
    const animal = {...base, fullness: 5, health: 20, intimacy: 10};
    assert.equal((await at(animal, '2026-12-07T23:59:59Z')).health, 20);
    const first = await at(animal, '2026-12-08T00:00:00Z');
    assert.equal(first.fullness, 0);
    assert.equal(first.health, 0);
    assert.equal(first.intimacy, 10);
    assert.equal(first.bubble, 'HEALTH');
    assert.equal((await at(animal, '2026-12-09T00:00:00Z')).intimacy, 7);
    const long = await at(animal, '2036-12-09T00:00:00Z');
    assert.equal(long.intimacy, 0);
    assert.equal(long.health, 0);
});

test('snapshot taken exactly at Korea 09:00 is not checked twice and earlier clocks do not reverse state', async () => {
    const animal = {...base, serverTime: '2026-12-08T00:00:00Z', fullness: 0, health: 20};
    assert.equal((await at(animal, animal.serverTime)).health, 20);
    assert.deepEqual(await at(animal, '2026-12-07T23:59:59Z'), animal);
    const legacy = {...base, serverTime: undefined};
    assert.deepEqual(await at(legacy, '2026-12-09T00:00:00Z'), legacy);
});
