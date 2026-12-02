import 'reflect-metadata';
import { Body, Controller, Get, Headers, Module, Param, ParseUUIDPipe, Post, Put, ValidationPipe } from '@nestjs/common';
import { NestFactory } from '@nestjs/core';
import { TypeOrmModule } from '@nestjs/typeorm';
import { randomBytes, randomUUID } from 'node:crypto';
import type { Request, Response, NextFunction } from 'express';
import helmet from 'helmet';
import { database } from './database';
import { Dashboard } from './dashboard.entity';
import { PanelsService, owner } from './panels.service';
import { SavePanel } from './panel.dto';
import { presets, stickers } from './styles';

@Controller()
class Api {
  constructor(private readonly panels: PanelsService) {}

  @Post('sessions') session() { return { token: randomBytes(32).toString('hex') }; }
  @Get('style-presets') styles() { return presets; }
  @Get('stickers') assets() { return stickers; }
  @Get('feed') feed() { return this.panels.feed(); }

  @Post('dashboards')
  create(@Body() input: SavePanel, @Headers('authorization') auth?: string) {
    return this.panels.create(input, owner(auth));
  }

  @Get('dashboards/:id')
  read(@Param('id', ParseUUIDPipe) id: string, @Headers('authorization') auth?: string) {
    return this.panels.read(id, auth ? owner(auth) : undefined);
  }

  @Put('dashboards/:id')
  save(@Param('id', ParseUUIDPipe) id: string, @Body() input: SavePanel, @Headers('authorization') auth?: string) {
    return this.panels.save(id, owner(auth), input);
  }

  @Post('dashboards/:id/publish')
  publish(@Param('id', ParseUUIDPipe) id: string, @Headers('authorization') auth?: string) {
    return this.panels.publish(id, owner(auth));
  }

  @Post('dashboards/:id/remix')
  async remix(@Param('id', ParseUUIDPipe) id: string, @Headers('authorization') auth?: string) {
    const identity = owner(auth);
    const { title, spec } = await this.panels.read(id);
    return this.panels.create({ title, spec }, identity, id);
  }
}

@Module({
  imports: [TypeOrmModule.forRoot(database.options), TypeOrmModule.forFeature([Dashboard])],
  controllers: [Api], providers: [PanelsService],
})
class AppModule {}

async function bootstrap() {
  const app = await NestFactory.create(AppModule);
  app.setGlobalPrefix('api');
  app.use(helmet());
  app.use((_req: Request, res: Response, next: NextFunction) => {
    res.setHeader('X-Request-Id', randomUUID());
    next();
  });
  if (process.env.CORS_ORIGIN) app.enableCors({ origin: process.env.CORS_ORIGIN });
  app.useGlobalPipes(new ValidationPipe({ transform: true, whitelist: true, forbidNonWhitelisted: true }));
  app.enableShutdownHooks();
  await app.listen(Number(process.env.PORT || 3000));
}
void bootstrap();
