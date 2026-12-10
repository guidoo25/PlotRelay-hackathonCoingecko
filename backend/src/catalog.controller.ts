import { readFile } from 'node:fs/promises';
import { join } from 'node:path';
import { Controller, Get, Query } from '@nestjs/common';
import { mosaicTemplates, presets } from './styles';
import { VisualizationsService } from './visualizations/visualizations.service';

@Controller()
export class CatalogController {
  constructor(private readonly visualizationsService: VisualizationsService) {}

  @Get('visualizations')
  visualizations() {
    return this.visualizationsService.listCatalog();
  }

  @Get('chart-effects') effects() {
    return [];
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

  @Get('visualizations/context')
  visualizationContext(
    @Query('walletType') walletType?: string,
    @Query('tokenType') tokenType?: string,
    @Query('category') category?: string,
    @Query('scope') scope?: string,
    @Query('size') size?: string,
    @Query('aiSelectable') aiSelectable?: string,
    @Query('inAppEditor') inAppEditor?: string,
  ) {
    return this.visualizationsService.listContext({
      walletType,
      tokenType,
      category,
      scope,
      size,
      aiSelectable,
      inAppEditor,
    });
  }
}
