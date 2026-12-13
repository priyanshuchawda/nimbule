(() => {
  // Avoid loading the production analytics beacon during local previews.
  if (window.location.hostname !== 'nimbule.pages.dev') return;
  const beacon = document.createElement('script');
  beacon.src = 'https://static.cloudflareinsights.com/beacon.min.js';
  beacon.defer = true;
  beacon.dataset.cfBeacon = JSON.stringify({ token: 'b36deb0787eb4a76bf2b74d700fa0419' });
  document.head.append(beacon);
})();
