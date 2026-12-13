import { mkdir, readFile } from 'node:fs/promises';
import { resolve } from 'node:path';
import sharp from 'sharp';

const root = resolve(import.meta.dirname, '..');
const repository = resolve(root, '..');
const output = resolve(root, 'public/images');

const widgetSources = [
  ['clock.webp', 'app/src/main/res/drawable-nodpi/widget_clock_preview.png'],
  ['music-capsule.webp', 'app/src/main/res/drawable-nodpi/widget_music_preview.png'],
  ['music-banner.webp', 'app/src/main/res/drawable-nodpi/widget_music_rich_preview.png'],
  ['smart-glance.webp', 'app/src/main/res/drawable-nodpi/widget_now_preview.png'],
  ['weather.webp', 'app/src/main/res/drawable-nodpi/widget_weather_preview.png'],
  ['photo.webp', 'app/src/main/res/drawable-nodpi/widget_photo_preview.png'],
  ['transit.webp', 'app/src/main/res/drawable-nodpi/widget_transit_preview.png'],
];

await mkdir(resolve(output, 'widgets'), { recursive: true });

for (const [name, sourcePath] of widgetSources) {
  const destination = resolve(output, 'widgets', name);
  await sharp(resolve(repository, sourcePath))
    .resize({ width: 1100, height: 1100, fit: 'inside', withoutEnlargement: true })
    .webp({ quality: 91, alphaQuality: 100, effort: 5 })
    .toFile(destination);
}

const homeCapture = resolve(repository, 'screenshots/home-ui-polish.png');
await sharp(homeCapture)
  .resize({ width: 900, height: 1900, fit: 'inside', withoutEnlargement: true })
  .webp({ quality: 82, effort: 5 })
  .toFile(resolve(output, 'home-screen.webp'));

const brandMark = await readFile(resolve(root, 'public/brand-mark.svg'));
for (const size of [192, 512]) {
  await sharp(brandMark)
    .resize(size, size)
    .png()
    .toFile(resolve(root, `public/icon-${size}.png`));
}

const socialBackdrop = Buffer.from(`
<svg width="1200" height="630" viewBox="0 0 1200 630" xmlns="http://www.w3.org/2000/svg">
  <defs>
    <linearGradient id="mark" x1="0" y1="1" x2="1" y2="0">
      <stop stop-color="#8057f5"/><stop offset="1" stop-color="#c7a7ff"/>
    </linearGradient>
    <radialGradient id="wash"><stop stop-color="#e2d9ff"/><stop offset="1" stop-color="#f5f2ea"/></radialGradient>
  </defs>
  <rect width="1200" height="630" fill="#f5f2ea"/>
  <circle cx="1030" cy="315" r="360" fill="url(#wash)"/>
  <path d="M800 0h400v630H890c120-130 124-361-90-630Z" fill="#e2e9d9" opacity=".78"/>
  <rect x="74" y="70" width="56" height="56" rx="18" fill="#22262e"/>
  <path d="M88 110 97 86c1-3 3-3 5-1l9 11 6-12c1-3 4-2 4 1l-8 25c-1 3-3 3-5 1l-9-11-7 14c-1 2-4 1-4-1Z" fill="url(#mark)"/>
  <text x="148" y="106" font-family="Arial,sans-serif" font-size="25" font-weight="700" fill="#22262e">nimbule.</text>
  <text x="76" y="211" font-family="Arial,sans-serif" font-size="15" font-weight="700" letter-spacing="3" fill="#7052c7">EXPRESSIVE WIDGETS FOR ANDROID</text>
  <text x="72" y="313" font-family="Arial,sans-serif" font-size="66" font-weight="700" letter-spacing="-3" fill="#22262e">Your home screen.</text>
  <text x="72" y="390" font-family="Arial,sans-serif" font-size="66" font-weight="700" letter-spacing="-3" fill="#22262e">More you.</text>
  <text x="78" y="454" font-family="Arial,sans-serif" font-size="23" fill="#555b62">Time, music and everyday moments,</text>
  <text x="78" y="487" font-family="Arial,sans-serif" font-size="23" fill="#555b62">shaped around your home screen.</text>
  <rect x="76" y="530" width="228" height="48" rx="24" fill="#252d2a"/>
  <text x="104" y="561" font-family="Arial,sans-serif" font-size="16" font-weight="700" fill="#fff">Explore Nimbule</text>
  <rect x="836" y="28" width="300" height="574" rx="38" fill="#252d2a"/>
</svg>`);

const capture = sharp(homeCapture).resize({
  width: 284,
  height: 548,
  fit: 'contain',
  withoutEnlargement: true,
});
const captureBuffer = await capture.png().toBuffer();
const captureMetadata = await sharp(captureBuffer).metadata();
const imageMask = Buffer.from(
  `<svg width="${captureMetadata.width}" height="${captureMetadata.height}" xmlns="http://www.w3.org/2000/svg"><rect width="100%" height="100%" rx="28" fill="white"/></svg>`,
);
const roundedCapture = await sharp(captureBuffer)
  .composite([{ input: imageMask, blend: 'dest-in' }])
  .png()
  .toBuffer();

await sharp(socialBackdrop)
  .composite([{ input: roundedCapture, left: 844, top: 41 }])
  .png()
  .toFile(resolve(output, 'nimbule-social.png'));

console.info(
  `Prepared ${widgetSources.length} source widget previews, a device capture and brand icons.`,
);
