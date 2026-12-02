import {Controller,Get} from '@nestjs/common';
import {mosaicTemplates,presets,stickers} from './styles';
@Controller()
export class CatalogController {
  @Get('style-presets') styles() { return presets; }
  @Get('stickers') assets() { return stickers; }
  @Get('mosaic-templates') templates() { return mosaicTemplates; }
}
