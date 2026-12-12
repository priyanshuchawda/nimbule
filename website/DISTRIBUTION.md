# Zero-cost distribution and deployment

## Decisions

- Website: Astro static output on Cloudflare Pages at [nimbule.pages.dev](https://nimbule.pages.dev). Wrangler Pages CLI publishes the static asset path; no SSR, database, R2, custom domain, billing activation, or paid add-on.
- APK: GitHub Releases is the planned public distribution channel. No production APK is published yet.
- Source and feedback: GitHub repository and Issues.
- Analytics and indexing: Cloudflare Web Analytics uses its free beacon. Google Search Console property verification remains a manual account step for `https://nimbule.pages.dev/`.
- Google Play and Android's 20-device limited-distribution program are not used.

## Local development

From `website/`, run `pnpm install --frozen-lockfile`, `pnpm dev`, and `pnpm build`. Build output is `dist/`.

## Cloudflare deployment

Cloudflare Pages serves the built files. Deploy with Wrangler from `website/`:

```powershell
pnpm deploy
```

The live site uses the Pages host `nimbule.pages.dev`. Do not attach a custom domain, enable billing, or add paid services. GitHub Actions CI/CD is disabled; build and deploy locally with the authenticated Wrangler CLI.

The site is fully static and uses no Pages Functions or dynamic Worker routes.

## Release distribution

The site currently serves `/api/v1/releases/latest.json` with `status: no_public_release` and null artifact fields. Keep that state until a production-signed APK and verified release record exist.

A future GitHub Release must use the established production signing key, never a debug key, and include package ID, version name/code, minimum Android version, byte size, SHA-256, signing certificate fingerprint and release notes. Website release metadata must come from verified release artifacts; do not invent links or checksums.

## Android installation approach

Google Play and the 20-device limited-distribution program are out of scope. No Android developer account or package registration has been created as part of website work. For an unregistered direct APK, Android may require its advanced sideload flow, with additional warnings and setup steps. The site explains this and the flow must be rechecked against the target Android release before publishing any APK. This does not alter the Android application.

## Remaining release gates

- Confirm a production signing key and fingerprint through the release owner; no signing identity is created or changed by this website.
- Verify the APK package, version, signature and checksum before attaching it to GitHub Releases.
- Review app privacy statements and third-party endpoint terms before publishing a final public privacy policy.
- Test the download and upgrade path from a clean Android device.
- Keep Cloudflare on its free Workers plan; do not enable billing or paid services.


