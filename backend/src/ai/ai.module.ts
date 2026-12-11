import { Body, Controller, Module, Post, UseGuards } from '@nestjs/common';
import { ArrayMaxSize, IsArray, IsIn, IsOptional, IsString, MaxLength } from 'class-validator';
import { TypeOrmModule } from '@nestjs/typeorm';
import { AuthModule } from '../auth/auth.module';
import { MarketAuthGuard } from '../auth/wallet';
import { MarketModule } from '../market/market.module';
import { Visualization } from '../visualizations/visualization.entity';
import { VisualizationsService } from '../visualizations/visualizations.service';
import { AiMosaicService } from './ai-mosaic.service';

class GenerateMosaicDto {
  @IsOptional() @IsString() @MaxLength(64) wallet?: string;
  @IsOptional() @IsString() @MaxLength(1500) prompt?: string;
  @IsOptional() @IsIn(['es', 'en']) language?: 'es' | 'en';
  @IsOptional() @IsArray() @ArrayMaxSize(12) @IsString({ each: true }) excludeIds?: string[];
}

@UseGuards(MarketAuthGuard)
@Controller('ai')
class AiController {
  constructor(private readonly aiMosaic: AiMosaicService) {}

  @Post('mosaic')
  generate(@Body() body: GenerateMosaicDto) {
    return this.aiMosaic.generateMosaic({
      wallet: body.wallet,
      prompt: body.prompt,
      language: body.language,
      excludeIds: body.excludeIds,
    });
  }
}

@Module({
  imports: [AuthModule, MarketModule, TypeOrmModule.forFeature([Visualization])],
  controllers: [AiController],
  providers: [VisualizationsService, AiMosaicService],
})
export class AiModule {}
