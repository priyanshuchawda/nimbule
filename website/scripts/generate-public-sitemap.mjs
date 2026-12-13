import { readFile, writeFile } from 'node:fs/promises';
import { join } from 'node:path';

const distDirectory = join(process.cwd(), 'dist');
const generatedSitemap = await readFile(join(distDirectory, 'sitemap-0.xml'), 'utf8');
const locations = [...generatedSitemap.matchAll(/<loc>([^<]+)<\/loc>/g)].map((match) =>
  match[1].replaceAll('&amp;', '&'),
);

if (locations.length === 0) {
  throw new Error('Astro generated no sitemap URLs.');
}

for (const location of locations) {
  const url = new URL(location);
  if (url.origin !== 'https://nimbule.pages.dev') {
    throw new Error(`Unexpected sitemap URL origin: ${location}`);
  }
}

const escapeXml = (value) =>
  value.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;');

const sitemap = [
  '<?xml version="1.0" encoding="UTF-8"?>',
  '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">',
  ...locations.flatMap((location) => [
    '  <url>',
    `    <loc>${escapeXml(location)}</loc>`,
    '  </url>',
  ]),
  '</urlset>',
  '',
].join('\n');

await writeFile(join(distDirectory, 'sitemap.xml'), sitemap, 'utf8');
console.log(`Generated sitemap.xml with ${locations.length} URLs.`);
