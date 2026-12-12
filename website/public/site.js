const themeButton = document.querySelector('#theme-toggle');
const validThemes = ['system', 'light', 'dark'];
let theme = localStorage.getItem('nimbule-theme') || 'system';
if (!validThemes.includes(theme)) theme = 'system';
function applyTheme() {
  document.documentElement.dataset.theme = theme;
  themeButton?.setAttribute('aria-label', `Color theme: ${theme}. Activate to change.`);
  themeButton?.setAttribute('title', `Color theme: ${theme}`);
}
applyTheme();
themeButton?.addEventListener('click', () => {
  theme = validThemes[(validThemes.indexOf(theme) + 1) % validThemes.length];
  localStorage.setItem('nimbule-theme', theme);
  applyTheme();
});
const preview = document.querySelector('#preview');
const widget = document.querySelector('#widget');
const sample = document.querySelector('#sample');
if (preview && widget && sample) {
  const titles = { clock: ['Time, in bloom.', 'A little more you.'], music: ['Now playing', 'Daydream · Nimbule'], glance: ['Good morning', '24° · Pune'] };
  widget.addEventListener('change', () => {
    const kind = widget.value;
    document.querySelector('#sample-title').textContent = titles[kind][0];
    document.querySelector('#sample-copy').textContent = titles[kind][1];
    document.querySelector('#sample-label').textContent = { clock: 'SATURDAY · 9:41', music: 'LISTENING NOW', glance: 'YOUR DAY' }[kind];
    sample.dataset.kind = kind;
  });
  document.querySelector('#size').addEventListener('change', (event) => sample.dataset.size = event.target.value);
  document.querySelector('#wallpaper').addEventListener('change', (event) => preview.dataset.wallpaper = event.target.value);
  document.querySelectorAll('[name=palette]').forEach((input) => input.addEventListener('change', (event) => preview.dataset.palette = event.target.value));
  document.querySelector('#dark').addEventListener('change', (event) => preview.classList.toggle('dark', event.target.checked));
}
