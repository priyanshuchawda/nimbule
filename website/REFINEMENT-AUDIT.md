# Nimbule website refinement audit

Baseline checked 12 December 2026 against the live Pages site, local Astro source, Android widget manifest/resources and available device captures. Android files were read only.

## Live browser baseline

- The production home route and Widget Studio render at desktop and mobile widths. At 390 px, the header squeezes its navigation links to 9 px. The homepage hero illustration is not an app screenshot.
- At 1280 px, the hero is balanced but the page uses a repeated four-card grid and a long illustrated phone composition.
- Dark mode changes `body` colors while the document background remains transparent; the Studio's preview dark mode applies a brightness filter.
- The Studio has three simplified glyph/text previews, transform-based size changes, no reset or shareable state, and no local image selection.

## Source findings

- The gallery groups the clock, all music, Smart Glance/weather and Pune transit into four cards. Photo and standalone weather are absent, and music styles are not explained separately.
- The homepage embeds a CSS phone illustration, a fixed `Saturday, Dec 12`, fixed weather sample and a repeated `v0.9.24` development label. Release and download pages repeat version data.
- Global styles are compressed into long lines with repeated dark-mode declarations and unused selectors. Gallery images use `object-fit: cover`.
- The shared layout has canonical URLs and a Cloudflare Analytics beacon, but no Open Graph image, Twitter card, skip link, or responsive navigation control. Theme persistence calls `localStorage` without a failure fallback.
- `public/sitemap.xml` is hand-maintained. The static latest-release endpoint accurately reports that there is no public release.
- Package scripts provide build and deployment only; there is no Astro type-check or browser/accessibility command. GitHub Actions workflows are absent by design.

## Authentic material available

- `screenshots/home-ui-polish.png` is a real Android home-screen capture showing the Music, Smart Glance and Scallop Clock widgets.
- `app/src/main/res/drawable-nodpi/` contains app-provided widget picker previews for clock, music, Smart Glance, photo, transit and weather.
- The Android manifest declares Music Player, Scallop Clock, Smart Glance, Weather, Photo, and Bus & Metro app widgets. Source also contains a vinyl renderer and scheduled wallpaper day-part behavior. A public production APK and production signing identity are not present in this website work scope.

## Measurements and scope

- Baseline viewport captures: 1280 × 720 and 390 × 844.
- Browser inspection found no horizontal page overflow at 390 px; the navigation remains too small to use comfortably.
- No Lighthouse score or automated accessibility score is claimed for the baseline. No production APK, signing setup, Android behavior change, CI/CD workflow, or production deployment is part of this refinement pass.
