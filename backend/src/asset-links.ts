import type { Request, Response } from 'express';

export function assetLinks(_req: Request, res: Response) {
  // Solana's URISourceVerifier requires an exact MIME match. res.json adds a charset.
  res.setHeader('Content-Type', 'application/json');
  res.end(JSON.stringify([{
    relation: ['delegate_permission/common.handle_all_urls'],
    target: {
      namespace: 'android_app',
      package_name: 'com.plotrelay.guido',
      sha256_cert_fingerprints: ['48:3A:C7:96:2E:2C:01:0A:C3:12:15:FA:8F:6B:F5:B4:C8:3A:A9:B8:62:01:88:96:54:C9:41:6B:F0:4B:20:38'],
    },
  }]));
}
