import { readdir, readFile } from 'node:fs/promises';
import { resolve, relative } from 'node:path';

const dist = resolve(import.meta.dirname, '..', 'dist');
const failures = [];
const htmlFiles = [];

async function walk(directory) {
  for (const entry of await readdir(directory, { withFileTypes: true })) {
    const path = resolve(directory, entry.name);
    if (entry.isDirectory()) await walk(path);
    else if (entry.name.endsWith('.html')) htmlFiles.push(path);
  }
}

await walk(dist);
for (const file of htmlFiles) {
  const html = await readFile(file, 'utf8');
  const refs = [...html.matchAll(/(?:href|src)="([^"#]+)"/g)].map((match) => match[1]);
  for (const ref of refs) {
    if (/^(?:https?:|mailto:|tel:|data:|blob:|javascript:)/i.test(ref)) continue;
    const pathname = decodeURIComponent(ref.split(/[?#]/)[0]);
    if (!pathname.startsWith('/')) continue;
    const target = resolve(dist, `.${pathname}`);
    const candidates = [target, `${target}.html`, resolve(target, 'index.html')];
    let found = false;
    for (const candidate of candidates) {
      try {
        await readFile(candidate);
        found = true;
        break;
      } catch {
        /* Try the other static route forms. */
      }
    }
    if (!found) failures.push(`${relative(dist, file)} -> ${ref}`);
  }
}

if (failures.length) {
  console.error(`Found ${failures.length} broken local references:\n${failures.join('\n')}`);
  process.exitCode = 1;
} else {
  console.info(`Checked ${htmlFiles.length} HTML pages; all local href/src targets exist.`);
}
