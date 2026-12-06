import { readFile } from 'node:fs/promises';
import { join } from 'node:path';
import { Controller, Get } from '@nestjs/common';
import { mosaicTemplates, presets } from './styles';

@Controller()
export class CatalogController {
  @Get('visualizations') async visualizations() {
    return JSON.parse(await readFile(join(__dirname, '../visualizations/catalog.json'), 'utf8'));
  }
  @Get('chart-effects') effects() {
    return [
      { id: 'fire', label: 'Fuego en máximos', labelEn: 'Fire at highs', category: 'effects', suggestedAnchor: 'high', assetUrl: 'sticker-assets/flame-v1.png', thumbnailUrl: 'sticker-assets/flame-v1.png' },
      { id: 'radioactive', label: 'Zona radioactiva', labelEn: 'Radioactive zone', category: 'effects', suggestedAnchor: 'high', assetUrl: 'sticker-assets/radioactive-v1.png', thumbnailUrl: 'sticker-assets/radioactive-v1.png' },
      { id: 'electric', label: 'Último punto eléctrico', labelEn: 'Electric latest point', category: 'effects', suggestedAnchor: 'latest', assetUrl: 'sticker-assets/lightning-v1.png', thumbnailUrl: 'sticker-assets/lightning-v1.png' },
    ];
  }
  @Get('style-presets') styles() { return presets; }

  @Get('stickers') async assets() {
    const entries: { id: string; label: string; category?: string; glyph?: string; ext?: string }[] = JSON.parse(
      await readFile(join(__dirname, '../stickers/catalog.json'), 'utf8'),
    );
    return entries.map((entry) => {
      const ext = entry.ext || 'png';
      return {
        ...entry,
        assetUrl: `sticker-assets/${entry.id}.${ext}`,
        thumbnailUrl: `sticker-assets/${entry.id}.${ext}`,
      };
    });
  }

  @Get('textures') async textures() {
    const entries: { id: string; label: string; mode: string }[] = JSON.parse(
      await readFile(join(__dirname, '../textures/catalog.json'), 'utf8'),
    );
    return entries.map((entry) => ({
      ...entry,
      assetUrl: 'texture-assets/' + entry.id + '.png',
      thumbnailUrl: 'texture-assets/' + entry.id + '-thumb.png',
    }));
  }

  @Get('mosaic-templates') templates() { return mosaicTemplates; }
}
