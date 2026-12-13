import { dynamicRives } from './visualizations/dynamic-rives';
import { Type } from 'class-transformer';
import { Validate, ValidatorConstraint, ValidationArguments, ArrayMaxSize, ArrayMinSize, IsArray, IsBoolean, IsDefined, IsIn, IsInt, IsNumber, IsOptional, IsString, IsUrl, Matches, Max, MaxLength, Min, ValidateNested } from 'class-validator';
import { presets } from './styles';
import { VISUALIZATIONS_SEED } from './visualizations/visualizations.seed';

// These ids ship in the Seeker editor only. Keep them out of the public AI catalog.
const VISUALIZATION_IDS = [...dynamicRives.map(v => v.id), ...VISUALIZATIONS_SEED.map((item) => item.id),
  'seeker-reactor-v1', 'seeker-observatory-v1', 'seeker-lighthouse-v1', 'seeker-conch-v1'];

class Sticker {
  @Matches(/^[a-z0-9-]{1,64}$/) assetId!: string;
  @IsNumber() @Min(0) @Max(1) x!: number;
  @IsNumber() @Min(0) @Max(1) y!: number;
  @IsOptional() @IsIn(['free', 'high', 'low', 'latest']) anchor?: string;
  @IsOptional() @IsNumber() @Min(0.5) @Max(3) scale?: number;
}

class ChartEffect {
  @IsIn(['fire', 'radioactive', 'electric']) kind!: string;
  @IsIn(['high', 'low', 'latest']) anchor!: string;
}

class MoodStickers {
  @IsOptional() @Matches(/^[a-z0-9-]{1,64}$/) bullish?: string;
  @IsOptional() @Matches(/^[a-z0-9-]{1,64}$/) bearish?: string;
  @IsOptional() @Matches(/^[a-z0-9-]{1,64}$/) neutral?: string;
}

class CustomToken {
  @IsOptional() @Matches(/^[0-9]{1,8}(?:[.][0-9]{1,2})?$/) budgetUsdc?: string;
  @IsOptional() @Matches(/^[0-9]{1,12}(?:[.][0-9]{1,18})?$/) targetUsd?: string;
  @Matches(/^[1-9A-HJ-NP-Za-km-z]{32,44}$/) mint!: string;
  @IsString() @MaxLength(24) symbol!: string;
  @IsOptional() @IsString() @MaxLength(200) name?: string;
  @IsOptional() @IsUrl({ protocols: ['https'], require_protocol: true }) @MaxLength(2048)
  image_url?: string;
}

@ValidatorConstraint({ name: 'shoppingCart', async: false })
class ShoppingCartConstraint {
  validate(id: string, args: ValidationArguments) {
    if (id !== 'shopping-cart-v1') return true;
    const items = (args.object as Chart).customTokens;
    return Array.isArray(items) && items.length >= 1 && items.length <= 6 &&
      new Set(items.map(t => t?.mint)).size === items.length &&
      items.every(t => t && t.mint !== 'EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v' &&
        Number(t.budgetUsdc) > 0 && (t.targetUsd == null || Number(t.targetUsd) > 0));
  }
}

export class Chart {
  @Validate(ShoppingCartConstraint)
  @IsOptional() @IsIn(VISUALIZATION_IDS) visualization?: string;
  @IsOptional() @IsNumber() @Min(0) @Max(100) stakingProgress?: number;
  @IsOptional() @IsNumber() @Min(0) @Max(100000) stakingDays?: number;
  @IsOptional() @IsNumber() @Min(0) @Max(1000000000) stakingRewardsSol?: number;
  @IsOptional() @IsBoolean() isUnstaking?: boolean;
  @IsOptional() @IsNumber() @Min(0) @Max(1000000000) entryPriceUsd?: number;
  @IsOptional() @IsNumber() @Min(-99) @Max(100000) targetPct?: number;
  @IsOptional() @IsInt() @Min(1) @Max(365) targetDays?: number;
  @IsOptional() @IsNumber() @Min(0) createdAtMs?: number;
  @IsOptional() @IsArray() @ArrayMaxSize(3) @ValidateNested({ each: true }) @Type(() => ChartEffect)
  effects?: ChartEffect[];
  @IsOptional() @IsIn(['line', 'area', 'bars']) chartType?: string;
  @IsOptional() @Matches(/^[a-z0-9-]{1,64}$/) textureId?: string;
  @IsOptional() @IsIn(['stamp', 'tile']) textureMode?: string;
  @IsOptional() @IsIn(['plain', 'leaf', 'crystal', 'pearl', 'stitch']) texture?: string;
  @IsOptional() @IsNumber() @Min(1) @Max(8) lineWidth?: number;
  @Matches(/^[1-9A-HJ-NP-Za-km-z]{32,44}$/) pool!: string;
  @IsOptional() @Matches(/^[1-9A-HJ-NP-Za-km-z]{32,44}$/) tokenMint?: string;
  @IsOptional() @IsString() @MaxLength(24) tokenSymbol?: string;
  @IsOptional() @Matches(/^[1-9A-HJ-NP-Za-km-z]{32,44}$/) portfolioWallet?: string;
  @IsOptional() @IsArray() @ArrayMaxSize(12) @ValidateNested({ each: true }) @Type(() => CustomToken)
  customTokens?: CustomToken[];
  @IsIn(['base_token_price_usd', 'volume_usd.h24', 'reserve_in_usd', 'transactions.h24', 'volume_interval_usd', 'pool_delta_summary']) metric!: string;
  @IsIn(presets.map(item => item.id)) preset!: string;
  @IsOptional() @IsArray() @ArrayMinSize(2) @ArrayMaxSize(5)
  @Matches(/^#[0-9a-f]{6}$/i, { each: true }) colors?: string[];
  @IsOptional() @IsArray() @ArrayMaxSize(12) @ValidateNested({ each: true }) @Type(() => Sticker)
  stickers?: Sticker[];
  @IsOptional() @ValidateNested() @Type(() => MoodStickers)
  moodStickers?: MoodStickers;
}

export const MOSAIC_MODES = [
  'mosaic4',
  'bento4',
  'row3',
  'bentoLeft3',
  'bentoRight3',
  'heroTop3',
  'row2',
  'asymLeft2',
  'asymRight2',
  'full1',
  'grid',
] as const;

export class MosaicPlacement {
  @IsInt() @Min(0) @Max(3) x!: number;
  @IsInt() @Min(0) @Max(3) y!: number;
  @IsInt() @Min(1) @Max(4) width!: number;
  @IsInt() @Min(1) @Max(4) height!: number;
}

export class MosaicCell {
  @IsString() @MaxLength(64) id!: string;
  @IsInt() @Min(1) @Max(2) span!: number;
  @IsOptional() @ValidateNested() @Type(() => MosaicPlacement) placement?: MosaicPlacement;
  @IsIn(['none', 'horizontal', 'vertical']) split!: string;
  @IsOptional() @IsInt() @Min(25) @Max(75) splitRatio?: number;
  @IsDefined() @ValidateNested() @Type(() => Chart) chart!: Chart;
  @IsOptional() @ValidateNested() @Type(() => Chart) miniChart?: Chart;
}

export class MosaicBlock {
  @IsString() @MaxLength(64) id!: string;
  @IsIn(MOSAIC_MODES) mode!: string;
  @IsArray() @ArrayMinSize(1) @ArrayMaxSize(12) @ValidateNested({ each: true }) @Type(() => MosaicCell)
  cells!: MosaicCell[];
}

export class PanelSpec {
  @IsArray() @ArrayMinSize(1) @ArrayMaxSize(12) @ValidateNested({ each: true }) @Type(() => Chart)
  charts!: Chart[];

  @IsOptional() @IsArray() @ArrayMinSize(1) @ArrayMaxSize(12) @ValidateNested({ each: true }) @Type(() => MosaicBlock)
  blocks?: MosaicBlock[];
}

export class SavePanel {
  @IsString() @Matches(/\S/) @MaxLength(120) title!: string;
  @IsDefined() @ValidateNested() @Type(() => PanelSpec) spec!: PanelSpec;
}

export class LayoutInput {
  @IsArray() @ArrayMinSize(1) @ArrayMaxSize(12)
  @ValidateNested({ each: true }) @Type(() => MosaicBlock)
  blocks!: MosaicBlock[];
}
