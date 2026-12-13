export const prerender = true;
import { releaseMetadata } from '../../../../data/release';

export async function GET() {
  return new Response(JSON.stringify(releaseMetadata, null, 2), {
    headers: {
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': 'public, max-age=300',
    },
  });
}
