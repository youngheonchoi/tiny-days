// Regenerate bundled policy fragments after reviewing docs; bump LegalPolicyService.VERSION on publication.
const fs = require('node:fs');
const path = require('node:path');
const root = path.resolve(__dirname, '..');
const target = path.join(root, 'backend/src/main/resources/policies');
fs.mkdirSync(target, {recursive: true});
const inline = text => text.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;')
    .replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>').replace(/`([^`]+)`/g, '<code>$1</code>');
for (const [kind, file] of [['privacy', 'privacy-policy-draft.md'], ['terms', 'terms-of-service-draft.md']]) {
    const lines = fs.readFileSync(path.join(root, 'docs', file), 'utf8').replaceAll('\r\n', '\n').split('\n---\n')[0].split('\n');
    const output = [], table = [];
    function flush() {
        if (!table.length) return;
        output.push('<div class="policy-table"><table>');
        table.filter(row => !/^[| :\-]+$/.test(row)).forEach((row, index) => {
            const tag = index === 0 ? 'th' : 'td';
            output.push('<tr>' + row.replace(/^\||\|$/g, '').split('|').map(cell => `<${tag}>${inline(cell.trim())}</${tag}>`).join('') + '</tr>');
        });
        output.push('</table></div>'); table.length = 0;
    }
    for (const line of lines) {
        if (line.startsWith('|')) { table.push(line); continue; }
        flush();
        if (!line.trim() || line.startsWith('# ') || line.startsWith('>')) continue;
        output.push(line.startsWith('## ') ? '<h2>' + inline(line.slice(3)) + '</h2>' : '<p>' + inline(line) + '</p>');
    }
    flush();
    fs.writeFileSync(path.join(target, kind + '.html'), output.join('\n') + '\n');
}
