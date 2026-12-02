import { readFile } from 'node:fs/promises';
import { join } from 'node:path';
import {Controller,Get} from '@nestjs/common';
import {mosaicTemplates,presets,stickers} from './styles';
@Controller()
export class CatalogController {
  @Get('style-presets') styles() { return presets; }
  @Get('stickers') assets() { return stickers; }
  @Get('textures') async textures() {
    const entries: {id:string;label:string;mode:string}[] = JSON.parse(await readFile(join(__dirname,'../textures/catalog.json'),'utf8'));
    return entries.map(entry => ({...entry,assetUrl:'texture-assets/'+entry.id+'.png',thumbnailUrl:'texture-assets/'+entry.id+'-thumb.png'}));
  }
  @Get('mosaic-templates') templates() { return mosaicTemplates; }
}
