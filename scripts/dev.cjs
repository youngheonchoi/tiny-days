const { spawn } = require('node:child_process');
const path = require('node:path');
const root = path.resolve(__dirname, '..');
const vite = spawn(process.execPath, [path.join(root, 'node_modules/vite/bin/vite.js')], { cwd: root, stdio: 'inherit' });
let desktop;
let stopping = false;
function stop(code = 0) {
  if (stopping) return;
  stopping = true;
  desktop?.kill();
  vite.kill();
  process.exitCode = code;
}
process.on('SIGINT', () => stop());
process.on('SIGTERM', () => stop());
vite.on('error', (error) => { console.error(error); stop(1); });
vite.on('exit', (code) => stop(code || 0));
(async () => {
  for (let attempt = 0; attempt < 120 && !stopping; attempt++) {
    try {
      const response = await fetch('http://127.0.0.1:5173', { signal: AbortSignal.timeout(500) });
      if (response.ok) {
        const env = { ...process.env, VITE_DEV_SERVER_URL: 'http://127.0.0.1:5173' };
        delete env.ELECTRON_RUN_AS_NODE;
        desktop = spawn(require('electron'), ['.'], { cwd: root, env, stdio: 'inherit' });
        desktop.on('error', (error) => { console.error(error); stop(1); });
        desktop.on('exit', (code) => stop(code || 0));
        return;
      }
    } catch {}
    await new Promise((resolve) => setTimeout(resolve, 250));
  }
  if (!stopping) { console.error('Vite startup timed out.'); stop(1); }
})();
