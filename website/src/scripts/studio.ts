import {
  Hct,
  QuantizerCelebi,
  Score,
  Scheme,
  argbFromHex,
  hexFromArgb,
  themeFromSourceColor,
} from '@material/material-color-utilities';

const form = document.querySelector<HTMLFormElement>('#studio-controls');
const stage = document.querySelector<HTMLElement>('#preview');
const sample = document.querySelector<HTMLElement>('#sample');
const status = document.querySelector<HTMLElement>('#studio-status');
if (!form || !stage || !sample || !status) throw new Error('Widget Studio controls are missing');

const widget = form.elements.namedItem('widget') as HTMLSelectElement;
const size = form.elements.namedItem('size') as HTMLSelectElement;
const wallpaper = form.elements.namedItem('wallpaper') as HTMLSelectElement;
const dark = form.elements.namedItem('dark') as HTMLInputElement;
let uploadedWallpaperSeed: number | null = null;
let uploadedWallpaperUrl: string | null = null;
let uploadedPhotoUrl: string | null = null;
const titles: Record<string, [string, string, string]> = {
  clock: ['9:41 · Saturday', 'Time, in bloom.', 'Your home screen, your rhythm.'],
  capsule: ['LISTENING NOW', 'Music Capsule', 'Daydream · Sample track'],
  vinyl: ['NOW PLAYING', 'Music Vinyl', 'Sample album · Nimbule'],
  poster: ['MUSIC PREVIEW', 'Music Poster', 'Artwork and playback details'],
  glance: ['GOOD MORNING', 'A little context.', 'Calendar and greeting · sample'],
  weather: ['LOCAL WEATHER', '24° · Sunny', 'Illustrative sample conditions'],
  photo: ['PHOTO WIDGET', 'A moment to keep.', 'Select a local sample image'],
  transit: ['PUNE TRANSIT', 'Your next connection.', 'Route information · sample'],
};

function setPalette(value: string) {
  stage!.dataset.palette = value;
  const source =
    value === 'lavender'
      ? '#8064ce'
      : value === 'peach'
        ? '#b76d48'
        : value === 'ocean'
          ? '#477b91'
          : '#577b4e';
  let seed = argbFromHex(source);
  if (value === 'wallpaper') {
    const wallpaperSeeds: Record<string, string> = {
      garden: '#577b4e',
      peony: '#a65e78',
      ocean: '#477b91',
      night: '#8797be',
    };
    seed = uploadedWallpaperSeed ?? argbFromHex(wallpaperSeeds[wallpaper!.value] ?? '#577b4e');
  }
  const palette = themeFromSourceColor(seed);
  const scheme: Scheme = dark!.checked ? palette.schemes.dark : palette.schemes.light;
  const surface = hexFromArgb(scheme.surface);
  const onSurface = hexFromArgb(scheme.onSurface);
  const primary = hexFromArgb(scheme.primaryContainer);
  stage!.style.setProperty('--widget', surface);
  stage!.style.setProperty('--widget-ink', onSurface);
  stage!.style.setProperty('--widget-accent', primary);
  sample!.style.setProperty('--widget-accent', primary);
  const tone = Hct.fromInt(seed).hue;
  stage!.setAttribute('aria-label', `Widget preview, ${value} palette, hue ${Math.round(tone)}`);
}

function update() {
  const kind = widget!.value;
  const [label, title, copy] = titles[kind] ?? titles.clock;
  sample!.dataset.kind = kind;
  sample!.querySelector<HTMLElement>('#sample-label')!.textContent = label;
  sample!.querySelector<HTMLElement>('#sample-title')!.textContent = title;
  sample!.querySelector<HTMLElement>('#sample-copy')!.textContent = copy;
  const musicArt = sample!.querySelector<HTMLImageElement>('.music-art');
  if (musicArt)
    musicArt.src =
      kind === 'poster'
        ? '/images/widgets/music-banner.webp'
        : '/images/widgets/music-capsule.webp';
  stage!.dataset.size = size!.value;
  stage!.dataset.wallpaper = wallpaper!.value;
  stage!.dataset.mode = dark!.checked ? 'dark' : 'light';
  for (const item of stage!.querySelectorAll<HTMLElement>('[data-preview]')) item.hidden = true;
  const selector =
    kind === 'clock'
      ? 'clock'
      : ['capsule', 'vinyl', 'poster'].includes(kind)
        ? 'music'
        : kind === 'glance'
          ? 'glance'
          : kind === 'photo'
            ? 'photo'
            : 'generic';
  stage!.querySelector<HTMLElement>(`[data-preview="${selector}"]`)!.hidden = false;
  setPalette(
    form!.querySelector<HTMLInputElement>('input[name="palette"]:checked')?.value ?? 'sage',
  );
}

form.addEventListener('input', update);
form.addEventListener('change', update);
function restoreFromUrl() {
  const params = new URLSearchParams(location.search);
  if (params.has('widget') && titles[params.get('widget')!]) widget.value = params.get('widget')!;
  if (params.has('size') && ['compact', 'standard', 'roomy'].includes(params.get('size')!))
    size.value = params.get('size')!;
  if (
    params.has('wallpaper') &&
    ['garden', 'peony', 'ocean', 'night'].includes(params.get('wallpaper')!)
  )
    wallpaper.value = params.get('wallpaper')!;
  const allowedPalettes = ['sage', 'lavender', 'peach', 'ocean', 'wallpaper'];
  const requestedPalette = params.get('palette');
  const palette = allowedPalettes.includes(requestedPalette ?? '')
    ? form!.querySelector<HTMLInputElement>(`input[name="palette"][value="${requestedPalette}"]`)
    : null;
  if (palette) palette.checked = true;
  dark.checked = params.get('mode') === 'dark';
}
restoreFromUrl();
update();

document.querySelector<HTMLButtonElement>('#reset')?.addEventListener('click', () => {
  form!.reset();
  history.replaceState(null, '', location.pathname);
  uploadedWallpaperSeed = null;
  if (uploadedWallpaperUrl) URL.revokeObjectURL(uploadedWallpaperUrl);
  if (uploadedPhotoUrl) URL.revokeObjectURL(uploadedPhotoUrl);
  uploadedWallpaperUrl = null;
  uploadedPhotoUrl = null;
  stage!.style.removeProperty('background-image');
  stage!.style.removeProperty('background-size');
  stage!.style.removeProperty('background-position');
  const photo = sample!.querySelector<HTMLImageElement>('.photo-art');
  if (photo) photo.src = '/images/widgets/photo.webp';
  const wallpaperInput = document.querySelector<HTMLInputElement>('#wallpaper-file');
  if (wallpaperInput) wallpaperInput.value = '';
  const photoInput = document.querySelector<HTMLInputElement>('#photo-file');
  if (photoInput) photoInput.value = '';
  update();
  status!.textContent = 'Preview restored to its defaults.';
});

document.querySelector<HTMLButtonElement>('#share')?.addEventListener('click', async () => {
  const url = new URL(location.href);
  url.search = '';
  url.searchParams.set('widget', widget.value);
  url.searchParams.set('size', size.value);
  url.searchParams.set('wallpaper', wallpaper.value);
  url.searchParams.set(
    'palette',
    form!.querySelector<HTMLInputElement>('input[name="palette"]:checked')?.value ?? 'sage',
  );
  if (dark.checked) url.searchParams.set('mode', 'dark');
  try {
    await navigator.clipboard.writeText(url.toString());
    status!.textContent = 'Share link copied.';
  } catch {
    history.replaceState(null, '', url);
    status!.textContent = 'Share link added to the address bar; copy it to share.';
  }
});

function localImagePicker(id: string, targetSelector: string, mode?: 'wallpaper') {
  const input = document.querySelector<HTMLInputElement>(id);
  input?.addEventListener('change', () => {
    const file = input.files?.[0];
    if (!file) return;
    const url = URL.createObjectURL(file);
    if (mode === 'wallpaper') {
      if (uploadedWallpaperUrl) URL.revokeObjectURL(uploadedWallpaperUrl);
      uploadedWallpaperUrl = url;
    } else {
      if (uploadedPhotoUrl) URL.revokeObjectURL(uploadedPhotoUrl);
      uploadedPhotoUrl = url;
    }
    const image = document.querySelector<HTMLImageElement>(targetSelector);
    if (image) {
      image.src = url;
      image.hidden = false;
    }
    if (mode === 'wallpaper') {
      stage!.style.backgroundImage = `linear-gradient(#0001,#0001), url("${url}")`;
      stage!.style.backgroundSize = 'cover';
      stage!.style.backgroundPosition = 'center';
      status!.textContent = 'Local wallpaper preview loaded. The image stays on this device.';
      const bitmap = new Image();
      bitmap.onload = () => {
        try {
          const canvas = document.createElement('canvas');
          canvas.width = 64;
          canvas.height = 64;
          const context = canvas.getContext('2d', { willReadFrequently: true });
          if (!context) throw new Error('Canvas unavailable');
          context.drawImage(bitmap, 0, 0, 64, 64);
          const rgba = context.getImageData(0, 0, 64, 64).data;
          const pixels: number[] = [];
          for (let i = 0; i < rgba.length; i += 4) {
            pixels.push((rgba[i + 3] << 24) | (rgba[i] << 16) | (rgba[i + 1] << 8) | rgba[i + 2]);
          }
          const colors = QuantizerCelebi.quantize(pixels, 128);
          uploadedWallpaperSeed = Score.score(colors, { desired: 1 })[0] ?? null;
          if (
            form!.querySelector<HTMLInputElement>('input[name="palette"]:checked')?.value ===
            'wallpaper'
          )
            setPalette('wallpaper');
          status!.textContent = 'Wallpaper colors extracted locally with Material Color Utilities.';
        } catch {
          status!.textContent =
            'Image loaded locally; color extraction is unavailable for this image.';
        }
      };
      bitmap.src = url;
    } else {
      sample!.querySelector<HTMLElement>('[data-preview="photo"]')!.hidden = false;
      status!.textContent = 'Local photo preview loaded. The image stays on this device.';
    }
    update();
    if (mode !== 'wallpaper')
      sample!.querySelector<HTMLElement>('[data-preview="photo"]')!.hidden = false;
  });
}
localImagePicker('#wallpaper-file', '#no-image-target', 'wallpaper');
localImagePicker('#photo-file', '.photo-art');
