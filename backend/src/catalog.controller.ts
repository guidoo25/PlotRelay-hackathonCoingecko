import { dynamicCatalog } from './visualizations/dynamic-rives';
import { readFile } from 'node:fs/promises';
import { join } from 'node:path';
import { Controller, Get, Query, Headers } from '@nestjs/common';
import { mosaicTemplates, presets } from './styles';
import { VisualizationsService } from './visualizations/visualizations.service';

@Controller()
export class CatalogController {
  constructor(private readonly visualizationsService: VisualizationsService) {}

  @Get('visualizations')
  async visualizations(@Query('rive') version?: string, @Headers('x-plotrelay-build') build?: string) {
    const catalog = (await this.visualizationsService.listCatalog()).filter(v =>
      v.id !== 'shopping-cart-v1' || Number(build) >= 6);
    if (version !== '1') return catalog;
    return [...catalog, ...dynamicCatalog(Number(build ?? 0))].sort((a,b) => a.sortOrder - b.sortOrder);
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
