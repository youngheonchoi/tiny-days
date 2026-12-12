// Regenerate bundled policy fragments after reviewing docs; bump LegalPolicyService.VERSION on publication.
const fs = require('node:fs');
const path = require('node:path');
const root = path.resolve(__dirname, '..');
const target = path.join(root, 'backend/src/main/resources/policies');
const inline = text => text.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;')
    .replace(/\[([^\]]+)\]\(((?:https:\/\/|mailto:)[^\s)]+)\)/g, '<a href="$2">$1</a>')
    .replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>').replace(/`([^`]+)`/g, '<code>$1</code>');

function renderPolicy(source) {
    const lines = source.replaceAll('\r\n', '\n').split('\n---\n')[0].split('\n');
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
    return output.join('\n') + '\n';
}

if (require.main === module) {
    fs.mkdirSync(target, {recursive: true});
    for (const [kind, file] of [['privacy', 'privacy-policy-draft.md'], ['terms', 'terms-of-service-draft.md']]) {
        const rendered = renderPolicy(fs.readFileSync(path.join(root, 'docs', file), 'utf8'));
        if (process.argv.includes('--publish') && /\[확정 필요|\[공개 전 확정\]/.test(rendered))
            throw new Error(`Unresolved policy fields: ${file}`);
        fs.writeFileSync(path.join(target, kind + '.html'), rendered);
    }
}

module.exports = {renderPolicy};
