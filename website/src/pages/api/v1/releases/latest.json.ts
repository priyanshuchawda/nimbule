export const prerender = true;

export async function GET() {
  return new Response(JSON.stringify({
    status: 'no_public_release', packageName: 'app.nimbule', versionName: null,
    versionCode: null, minAndroid: 'Android 16', channel: 'stable',
    downloadUrl: null, sizeBytes: null, sha256: null,
    signingCertificateSha256: null, releaseNotesUrl: null, updatedAt: null,
  }, null, 2), {
    headers: { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'public, max-age=300' },
  });
}


