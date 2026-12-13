import { PassModule, CatalogPass } from '../premium/pass';
import { BadRequestException, Body, Controller, Headers, Module, Post, UseGuards } from '@nestjs/common';
import { ArrayMaxSize, IsArray, IsIn, IsInt, IsOptional, IsString, Matches, MaxLength, Min } from 'class-validator';
import { TypeOrmModule } from '@nestjs/typeorm';
import { AuthModule } from '../auth/auth.module';
import { MarketAuthGuard } from '../auth/wallet';
import { MarketModule } from '../market/market.module';
import { Visualization } from '../visualizations/visualization.entity';
import { VisualizationsService } from '../visualizations/visualizations.service';
import { AiMosaicService, MOSAIC_PRESETS, type MosaicPreset } from './ai-mosaic.service';

class GenerateMosaicDto {
  @IsOptional() @Matches(/^[1-9A-HJ-NP-Za-km-z]{32,44}$/) wallet?: string;
  @IsOptional() @IsIn(MOSAIC_PRESETS) preset?: MosaicPreset;
  @IsOptional() @IsInt() @Min(1) periodDays?: number;
  @IsOptional() @IsIn(['es', 'en']) language?: 'es' | 'en';
  @IsOptional() @IsArray() @ArrayMaxSize(12) @IsString({ each: true }) @MaxLength(64, { each: true }) excludeIds?: string[];
}

@UseGuards(MarketAuthGuard)
@Controller('ai')
class AiController {
  constructor(private readonly aiMosaic: AiMosaicService, private readonly pass: CatalogPass) {}

  @Post('mosaic')
  async generate(@Body() body: GenerateMosaicDto, @Headers('x-plotrelay-build') build?: string, @Headers('authorization') auth?: string) {
    if ((body.preset === 'pnl' || body.preset === 'staking') && !body.wallet) {
      throw new BadRequestException('This preset requires a wallet');
    }
    const access = await this.pass.status(auth);
    return this.aiMosaic.generateMosaic({
      locked: new Set(access.owned ? [] : access.premiumIds),
      build: Number(build ?? 0),
      wallet: body.wallet,
      preset: body.preset,
      periodDays: body.periodDays,
      language: body.language,
      excludeIds: body.excludeIds,
    });
  }
}

@Module({
  imports: [PassModule, AuthModule, MarketModule, TypeOrmModule.forFeature([Visualization])],
  controllers: [AiController],
  providers: [VisualizationsService, AiMosaicService],
})
export class AiModule {}
