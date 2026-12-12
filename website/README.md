# Nimbule website

Static-first Astro site for the Nimbule Android project. The Android app stays at the repository root; website work lives under this directory.

## Local use

Uses Astro 7.5.1. Requires Node.js 20.19.0 or newer in the 20 line, or 22.12.0 or newer, and pnpm 12.28.0. The Astro version is pinned exactly in `package.json` and the lockfile.

```powershell
pnpm install --frozen-lockfile
pnpm dev
pnpm build
pnpm deploy
```

Build output is `dist/`. The Widget Studio is a browser-only visual preview with sample content. It does not install or emulate Android widgets.

## Zero-cost hosting

Deploy the static Astro output to the Cloudflare Pages project `nimbule` on the Free plan at `https://nimbule.pages.dev`. This is a Pages project, separate from the account-wide `workers.dev` subdomain. The project intentionally has no custom domain, R2 bucket, database, or paid binding. GitHub Actions runs a website-only build; production deployment uses Wrangler Pages CLI.

```powershell
pnpm deploy
```

This command builds the website and publishes `dist/` to the `nimbule` Pages project. No credentials belong in this repository.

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

Cloudflare Web Analytics uses its free privacy-focused beacon. The privacy page explains the collection. Google Search Console remains a free manual account step: verify the `https://nimbule.pages.dev/` URL-prefix property, then submit `/sitemap.xml`. No purchased domain is assumed.

## GitHub releases

GitHub Releases is the intended APK distribution channel. Attach only production-signed APKs and publish version, package, minimum Android version, file size, SHA-256, signing certificate fingerprint and release notes. Public publishing is a separate release action; website CI does not create Android releases.

## Status

The site is an in-progress product website. Legal and privacy pages are pre-release summaries. Current content should be reviewed against a release build before public distribution.


