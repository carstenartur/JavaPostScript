import { spawnSync } from 'node:child_process';
import { mkdir, copyFile, stat } from 'node:fs/promises';
const root = new URL('../', import.meta.url);
if (!process.argv.includes('--copy-only')) {
  const cmd = process.platform === 'win32' ? 'mvn.cmd' : 'mvn';
  const build = spawnSync(cmd, ['-B', '-Pbrowser', '-DskipTests', 'package'], {
    cwd: root, stdio: 'inherit', shell: process.platform === 'win32'
  });
  if (build.error) throw build.error;
  if (build.status !== 0) process.exit(build.status ?? 1);
}
await mkdir(new URL('./dist/', import.meta.url), { recursive: true });
for (const name of ['postscript.js', 'postscript.wasm', 'classes.wasm-runtime.js']) {
  const source = new URL('target/browser/' + name, root);
  if (!(await stat(source)).size) throw new Error('Empty generated product: ' + name);
  await copyFile(source, new URL('./dist/' + name, import.meta.url));
}
await copyFile(new URL('LICENSE', root), new URL('LICENSE', import.meta.url));
