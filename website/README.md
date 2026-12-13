# Nimbule website

Static-first Astro site for the Nimbule Android project. The Android app stays at the repository root; website work lives under this directory.

## Local use

Uses Astro 7.5.1, Wrangler 4.173.1, and pnpm 12.29.0. Requires Node.js 22.12.0 or newer; Node.js 26 LTS is the current recommended runtime. Direct package versions are pinned in `package.json` and the lockfile.

```powershell
pnpm install --frozen-lockfile
pnpm dev
pnpm build
pnpm verify
```

Build output is `dist/`. The Widget Studio is a browser-only visual preview with sample content. It does not install or emulate Android widgets.

## Zero-cost hosting

Deploy the static Astro output to the Cloudflare Pages project `nimbule` on the Free plan at `https://nimbule.pages.dev`. This is a Pages project, separate from the account-wide `workers.dev` subdomain. The project intentionally has no custom domain, R2 bucket, database, or paid binding. GitHub Actions CI/CD is disabled; build and deploy manually with the local toolchain and Wrangler Pages CLI.

```powershell
pnpm deploy
```

`pnpm verify` type-checks, formats, builds, checks local links, and runs Playwright browser and accessibility checks. Deploy only when explicitly requested using `pnpm deploy`; no credentials belong in this repository.

## Routes

- `/` product home
- `/widgets/` implemented widget overview
- `/studio/` interactive sample preview
- `/download/`, `/releases/` current release status
- `/guide/`, `/permissions/`, `/compatibility/`
- `/privacy/`, `/terms/`, `/support/`, `/security/`, `/about/`
- `/api/v1/releases/latest.json` machine-readable status

The endpoint currently states `no_public_release`; it must remain that way until a verified production APK and release process exist. `release-schema.json` describes the metadata contract. Never publish debug-signed APKs or invented checksum data.

## Analytics and indexing

Cloudflare Web Analytics uses its free privacy-focused beacon. The privacy page explains the collection. Google Search Console remains a free manual account step: verify the `https://nimbule.pages.dev/` URL-prefix property, then submit `/sitemap-index.xml`. No purchased domain is assumed.

## GitHub releases

GitHub Releases is the intended APK distribution channel. Attach only production-signed APKs and publish version, package, minimum Android version, file size, SHA-256, signing certificate fingerprint and release notes. Public publishing is a separate release action; website CI does not create Android releases.

## Status

The site is an in-progress product website. Legal and privacy pages are pre-release summaries. Current content should be reviewed against a release build before public distribution. For browser engines, run `pnpm exec playwright install chromium firefox webkit` once per machine. To measure Lighthouse against a local build, run `pnpm preview --host 127.0.0.1 --port 4321` in one terminal and `pnpm lighthouse` in another. GitHub Actions CI/CD remains disabled.
