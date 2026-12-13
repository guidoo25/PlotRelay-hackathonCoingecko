import express from 'express';
import {join} from 'node:path';
import 'reflect-metadata';
import {AppModule} from './app.module';
import {ValidationPipe} from '@nestjs/common';
import { NestFactory } from '@nestjs/core';
import { randomUUID } from 'node:crypto';
import type { Request, Response, NextFunction } from 'express';
import helmet from 'helmet';
import { apiProtectionMiddleware } from './security/rate-limit.middleware';
async function bootstrap() {
  const app = await NestFactory.create(AppModule);
  app.getHttpAdapter().getInstance().set('trust proxy', 1);
  app.setGlobalPrefix('api');
  // Digital Asset Links for the release certificate only.
  app.getHttpAdapter().getInstance().get('/.well-known/assetlinks.json', (_req: Request, res: Response) => {
    res.json([{
      relation: ['delegate_permission/common.handle_all_urls'],
      target: {
        namespace: 'android_app',
        package_name: 'com.plotrelay.guido',
        sha256_cert_fingerprints: ['48:3A:C7:96:2E:2C:01:0A:C3:12:15:FA:8F:6B:F5:B4:C8:3A:A9:B8:62:01:88:96:54:C9:41:6B:F0:4B:20:38'],
      },
    }]);
  });
  // Landing page: served before helmet so Rive's WebAssembly runtime is allowed by its own CSP.
  app.use('/', express.static(join(__dirname, '../landing'), {
    index: 'index.html',
    maxAge: '5m',
    setHeaders: res => {
      res.setHeader('Content-Security-Policy', [
        "default-src 'self'",
        "script-src 'self' 'wasm-unsafe-eval'",
        "style-src 'self' 'unsafe-inline'",
        "img-src 'self' data: blob:",
        "font-src 'self' data:",
        "connect-src 'self'",
        "worker-src 'self' blob:",
        "object-src 'none'",
        "base-uri 'self'",
      ].join('; '));
      res.setHeader('X-Content-Type-Options', 'nosniff');
    },
  }));
  app.use(helmet());
  app.use(apiProtectionMiddleware);
  app.use((_req: Request, res: Response, next: NextFunction) => {
    res.setHeader('X-Request-Id', randomUUID());
    next();
  });
  const corsOrigin = process.env.CORS_ORIGIN;
  if (corsOrigin) {
    const origins = corsOrigin.split(',').map((s) => s.trim()).filter(Boolean);
    app.enableCors({
      origin: origins.includes('*')
        ? true
        : (origin: string | undefined, callback: (err: Error | null, allow?: boolean) => void) => {
            if (!origin) return callback(null, true);
            const allowed = origins.some((pattern) =>
              pattern.endsWith(':*')
                ? origin.startsWith(pattern.slice(0, -1))
                : pattern === origin,
            );
            callback(null, allowed);
          },
    });
  }
  app.use('/api/texture-assets', express.static(join(__dirname,'../textures'), {
    immutable:true, maxAge:'1y', index:false, setHeaders: res => res.setHeader('Cross-Origin-Resource-Policy','cross-origin'),
  }));
  app.use('/api/visualization-assets', express.static(join(__dirname,'visualization-assets'), { index: false }));
  app.use('/api/visualization-assets', express.static(join(__dirname,'../visualizations'), { index: false }));
  app.use('/api/sticker-assets', express.static(join(__dirname,'../stickers'), {
    immutable:true, maxAge:'1y', index:false, setHeaders: res => res.setHeader('Cross-Origin-Resource-Policy','cross-origin'),
  }));
  app.use('/api/balance-frames', express.static(join(__dirname,'../balance-frames'), {
    immutable:true, maxAge:'1y', index:false, setHeaders: res => res.setHeader('Cross-Origin-Resource-Policy','cross-origin'),
  }));
  app.useGlobalPipes(new ValidationPipe({ transform: true, whitelist: true, forbidNonWhitelisted: true }));
  app.enableShutdownHooks();
  await app.listen(Number(process.env.PORT || 3000));
}
void bootstrap();
