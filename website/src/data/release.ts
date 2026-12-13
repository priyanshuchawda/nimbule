import { z } from 'zod';

const releaseIdentity = z.object({
  packageName: z.literal('app.nimbule'),
  minAndroid: z.string().min(1),
  channel: z.enum(['stable', 'beta']),
});

export const releaseMetadataSchema = z.discriminatedUnion('status', [
  releaseIdentity.extend({
    status: z.literal('no_public_release'),
    versionName: z.null(),
    versionCode: z.null(),
    downloadUrl: z.null(),
    sizeBytes: z.null(),
    sha256: z.null(),
    signingCertificateSha256: z.null(),
    releaseNotesUrl: z.null(),
    updatedAt: z.null(),
  }),
  releaseIdentity.extend({
    status: z.literal('available'),
    versionName: z.string().min(1),
    versionCode: z.number().int().positive(),
    downloadUrl: z.url({ protocol: /^https$/ }),
    sizeBytes: z.number().int().positive(),
    sha256: z.string().regex(/^[a-f\d]{64}$/i),
    signingCertificateSha256: z.string().regex(/^[a-f\d]{64}$/i),
    releaseNotesUrl: z.url({ protocol: /^https$/ }),
    updatedAt: z.iso.datetime(),
  }),
]);

export const releaseMetadata = releaseMetadataSchema.parse({
  status: 'no_public_release',
  packageName: 'app.nimbule',
  minAndroid: 'Android 16+',
  channel: 'stable',
  versionName: null,
  versionCode: null,
  downloadUrl: null,
  sizeBytes: null,
  sha256: null,
  signingCertificateSha256: null,
  releaseNotesUrl: null,
  updatedAt: null,
});
