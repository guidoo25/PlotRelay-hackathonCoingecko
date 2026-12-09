import { Body, Controller, Get, Headers, Param, ParseUUIDPipe, Post, Put } from '@nestjs/common';
import { PanelsService } from './panels.service';
import { WalletAuth } from './auth/wallet';
import { LayoutInput, SavePanel } from './panel.dto';
@Controller()
export class PanelsController {
  constructor(private readonly panels: PanelsService, private readonly auth: WalletAuth) { }

  @Post('dashboards')
  async create(@Body() input: SavePanel, @Headers('authorization') auth?: string) {
    return this.panels.create(input, await this.auth.owner(auth));
  }

  @Get('dashboards/:id')
  async read(@Param('id', ParseUUIDPipe) id: string, @Headers('authorization') auth?: string) {
    return this.panels.read(id, (await this.auth.optionalOwner(auth)) ?? undefined);
  }

  @Put('dashboards/:id')
  async save(@Param('id', ParseUUIDPipe) id: string, @Body() input: SavePanel, @Headers('authorization') auth?: string) {
    return this.panels.save(id, await this.auth.owner(auth), input);
  }

  @Get('dashboards/:id/layout')
  async layout(@Param('id', ParseUUIDPipe) id: string, @Headers('authorization') auth?: string) {
    return this.panels.layout(id, (await this.auth.optionalOwner(auth)) ?? undefined);
  }

  @Put('dashboards/:id/layout')
  async saveLayout(@Param('id', ParseUUIDPipe) id: string, @Body() layout: LayoutInput, @Headers('authorization') auth?: string) {
    return this.panels.saveLayout(id, await this.auth.owner(auth), layout);
  }

  @Post('dashboards/:id/publish')
  async publish(@Param('id', ParseUUIDPipe) id: string, @Headers('authorization') auth?: string) {
    return this.panels.publish(id, await this.auth.owner(auth));
  }

  @Post('dashboards/:id/remix')
  async remix(@Param('id', ParseUUIDPipe) id: string, @Headers('authorization') auth?: string) {
    const identity = await this.auth.owner(auth);
    const { title, spec } = await this.panels.read(id);
    return this.panels.create({ title, spec }, identity, id);
  }
}

