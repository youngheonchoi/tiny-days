const {test} = require('node:test');
const assert = require('node:assert/strict');
const load = () => import('../src/game/gift-clock.ts');
const initial = {
    giftId: null, position: 0.5, reward: 50, remaining: 5, points: '0',
    collected: false, lastCollectedId: null, serverTime: '2026-12-07T10:01:00Z',
};

test('gift survives five minutes and is replaced at the next hour without accumulating missed gifts', async () => {
    const {giftAt, hourlyGiftId} = await load();
    const first = giftAt(initial, Date.parse(initial.serverTime));
    assert.equal(first.giftId, '00000000-0000-4000-8000-000000079d7a');
    assert.equal(giftAt(initial, Date.parse('2026-12-07T10:59:59Z')).giftId, first.giftId);
    for (const time of ['2026-12-07T11:00:00Z', '2026-12-07T19:30:00Z']) {
        const next = giftAt(initial, Date.parse(time));
        assert.equal(next.giftId, hourlyGiftId(Date.parse(time)));
        assert.notEqual(next.giftId, first.giftId);
        assert.equal(next.remaining, 5);
        assert.ok(next.position >= 0.15 && next.position <= 0.85);
    }
});

test('pickup hides the current hour, exhaustion hides later hours, and Korea 09:00 resets the limit', async () => {
    const {giftAt, hourlyGiftId} = await load();
    const picked = {...initial, remaining: 4, lastCollectedId: hourlyGiftId(Date.parse(initial.serverTime))};
    assert.equal(giftAt(picked, Date.parse('2026-12-07T10:30:00Z')).giftId, null);
    assert.ok(giftAt(picked, Date.parse('2026-12-07T11:00:00Z')).giftId);
    const exhausted = {...picked, remaining: 0};
    assert.equal(giftAt(exhausted, Date.parse('2026-12-07T23:59:59Z')).giftId, null);
    const reset = giftAt(exhausted, Date.parse('2026-12-08T00:00:00Z'));
    assert.ok(reset.giftId);
    assert.equal(reset.remaining, 5);
});
