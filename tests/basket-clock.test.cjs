const {test} = require('node:test');
const assert = require('node:assert/strict');
const initial = {serverTime: '2026-12-08T00:00:00Z', arrivalAt: '2026-12-08T06:00:00Z', first: false, baskets: []};

test('basket arrives, expires at 3h and returns 6h after expiry without accumulating', async () => {
    const {basketAt, BASKET_HOUR: hour} = await import('../src/game/basket-clock.ts');
    const at = Date.parse(initial.arrivalAt);
    assert.equal(basketAt(initial, at - 1).id, null);
    assert.equal(basketAt(initial, at - 1).nextChange, at);
    const first = basketAt(initial, at);
    assert.equal(first.id, '00000000-0000-4000-8000-' + at.toString(16).padStart(12, '0'));
    assert.equal(first.nextChange, at + 3 * hour);
    assert.equal(basketAt(initial, at + 3 * hour - 1).id, first.id);
    assert.equal(basketAt(initial, at + 3 * hour).id, null);
    assert.equal(basketAt(initial, at + 3 * hour).nextChange, at + 9 * hour);
    assert.notEqual(basketAt(initial, at + 9 * hour).id, first.id);
    assert.equal(basketAt(initial, at + 9 * hour * 100 + hour).id,
        basketAt({...initial, arrivalAt: new Date(at + 9 * hour * 100).toISOString()}, at + 9 * hour * 100 + hour).id);
});

test('first basket never expires and readiness schedules a local repaint at the exact instant', async () => {
    const {basketAt, BASKET_HOUR: hour} = await import('../src/game/basket-clock.ts');
    const at = Date.parse(initial.arrivalAt);
    const first = {...initial, first: true, baskets: [{id: 'basket', readyAt: new Date(at + 3 * hour).toISOString()}]};
    assert.equal(basketAt(first, at).nextChange, at + 3 * hour);
    assert.equal(basketAt(first, at + 3 * hour).nextChange, Infinity);
    assert.equal(basketAt(first, at + 1000 * hour).id, basketAt(first, at).id);
});
