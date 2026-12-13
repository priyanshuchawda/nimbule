const themes = ['system', 'light', 'dark'];
const root = document.documentElement;
let theme = root.dataset.theme || 'system';

function saveTheme(value) {
  theme = value;
  root.dataset.theme = theme;
  try { localStorage.setItem('nimbule-theme', theme); } catch { /* Theme still works for this page view. */ }
  for (const button of document.querySelectorAll('.theme-toggle')) {
    const label = `Color theme: ${theme}. Activate to change.`;
    button.setAttribute('aria-label', label);
    button.setAttribute('title', `Color theme: ${theme}`);
    const text = button.querySelector('span');
    if (text) text.textContent = `Theme: ${theme}`;
  }
}

for (const button of document.querySelectorAll('.theme-toggle')) {
  button.addEventListener('click', () => saveTheme(themes[(themes.indexOf(theme) + 1) % themes.length]));
}
saveTheme(theme);

const mobileMenu = document.querySelector('.mobile-menu');
mobileMenu?.querySelectorAll('a').forEach((link) => link.addEventListener('click', () => { mobileMenu.open = false; }));
