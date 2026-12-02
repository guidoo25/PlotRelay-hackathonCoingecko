import {Controller,Get} from '@nestjs/common';
import {presets,stickers} from './styles';
@Controller()
export class CatalogController {
  @Get('style-presets') styles() { return presets; }
  @Get('stickers') assets() { return stickers; }

}
