const {test} = require('node:test');
const assert = require('node:assert/strict');

test('returning from another app refreshes once even when focus and visibility both fire', async () => {
    const {createActivationRefresh} = await import('../src/api/activation-refresh.ts');
    let focused = true, hidden = false, requests = 0;
    const changed = createActivationRefresh(() => focused && !hidden, () => requests++);
    focused = false;
    changed(); // blur
    focused = true;
    changed(); // focus
    changed(); // visibility notification for the same return
    assert.equal(requests, 1);
    focused = false;
    changed();
    focused = true;
    changed();
    assert.equal(requests, 2);
});

test('restoring a minimized window refreshes once in either event order', async () => {
    const {createActivationRefresh} = await import('../src/api/activation-refresh.ts');
    for (const visibilityFirst of [true, false]) {
        let focused = true, hidden = false, requests = 0;
        const changed = createActivationRefresh(() => focused && !hidden, () => requests++);
        focused = false;
        changed();
        hidden = true;
        changed();
        if (visibilityFirst) hidden = false;
        else focused = true;
        changed();
        assert.equal(requests, 0);
        focused = true;
        hidden = false;
        changed();
        changed();
        assert.equal(requests, 1);
    }
});

test('initial events and visibility changes without focus do not trigger a refresh', async () => {
    const {createActivationRefresh} = await import('../src/api/activation-refresh.ts');
    let focused = false, hidden = true, requests = 0;
    const changed = createActivationRefresh(() => focused && !hidden, () => requests++);
    changed();
    hidden = false;
    changed();
    assert.equal(requests, 0);
    focused = true;
    changed();
    changed();
    assert.equal(requests, 1);
});
