const fs = require('node:fs');
const path = require('node:path');
const { createHash } = require('node:crypto');

const root = path.resolve(__dirname, '..');
const metadata = require(path.join(root, 'package.json'));
const installer = path.join(root, 'release', `${metadata.build.productName} Setup ${metadata.version}.exe`);
const destination = path.join(root, 'backend/src/main/resources/static/website/downloads/Tiny-Days-Setup.exe');

if (!fs.existsSync(installer)) {
  throw new Error('Windows installer is missing. Run npm run dist:win first.');
}
const bytes = fs.readFileSync(installer);
if (bytes.subarray(0, 2).toString('ascii') !== 'MZ') {
  throw new Error('The installer is not a Windows executable.');
}
fs.mkdirSync(path.dirname(destination), { recursive: true });
fs.copyFileSync(installer, destination);
const copied = fs.readFileSync(destination);
const checksum = value => createHash('sha256').update(value).digest('hex');
if (checksum(bytes) !== checksum(copied)) throw new Error('Installer copy verification failed.');
console.log(`Website installer ready: ${destination}`);
console.log(`Version: ${metadata.version}; size: ${copied.length} bytes; SHA-256: ${checksum(copied)}`);
