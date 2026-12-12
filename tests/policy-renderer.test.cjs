const test = require('node:test');
const assert = require('node:assert/strict');
const {renderPolicy} = require('../scripts/prepare-policies.cjs');

test('public policy links stay usable while HTML and unsafe schemes cannot become active markup', () => {
    const html = renderPolicy('# 제목\n\n## 문의\n[자료](https://example.com/privacy?a=1&b=2)\n[메일](mailto:tiny.days.service@gmail.com)\n<img src=x onerror=alert(1)>\n[위험](javascript:alert)\n\n---\n\n내부 메모');
    assert.ok(html.includes('<a href="https://example.com/privacy?a=1&amp;b=2">자료</a>'));
    assert.ok(html.includes('<a href="mailto:tiny.days.service@gmail.com">메일</a>'));
    assert.ok(html.includes('&lt;img src=x onerror=alert(1)&gt;'));
    assert.ok(!html.includes('<img'));
    assert.ok(!html.includes('href="javascript:'));
    assert.ok(!html.includes('내부 메모'));
});
