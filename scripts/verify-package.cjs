const path = require('node:path');
const { createHash } = require('node:crypto');
const asar = require('@electron/asar');

// Check the actual archive bytes before an installer can be distributed.
// A source file changing during packaging can invalidate later file offsets.
function verifyArchive(archive) {
  asar.uncache(archive);
  let count = 0;
  function walk(directory, prefix = '') {
    for (const [name, entry] of Object.entries(directory.files || {})) {
      const filename = path.join(prefix, name);
      if (entry.files) {
        walk(entry, filename);
      } else if (entry.integrity && !entry.unpacked) {
        const content = asar.extractFile(archive, filename);
        const hash = createHash('sha256').update(content).digest('hex');
        if (hash !== entry.integrity.hash) {
          throw new Error(`Packaged file is corrupt: ${filename}. Rebuild without changing source files during packaging.`);
        }
        count++;
      }
    }
  }
  walk(asar.getRawHeader(archive).header);
  const metadata = JSON.parse(asar.extractFile(archive, 'package.json').toString());
  if (!metadata.main) throw new Error('Packaged app has no entry point.');
  asar.extractFile(archive, metadata.main);
  console.log(`Verified ${count} packaged files and app entry point.`);
}

module.exports = async ({ appOutDir }) => {
  verifyArchive(path.join(appOutDir, 'resources', 'app.asar'));
};

if (require.main === module) {
  verifyArchive(path.resolve(process.argv[2]));
}
