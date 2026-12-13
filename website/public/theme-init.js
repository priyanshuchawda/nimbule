(() => {
  let theme = 'system';

  try {
    const saved = window.localStorage.getItem('nimbule-theme');
    if (saved === 'light' || saved === 'dark' || saved === 'system') theme = saved;
  } catch {
    // The site still follows the operating-system theme when storage is blocked.
  }

  document.documentElement.dataset.theme = theme;
})();
