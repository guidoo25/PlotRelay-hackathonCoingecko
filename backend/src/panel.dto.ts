import { Type } from 'class-transformer';
import { ArrayMaxSize, ArrayMinSize, IsArray, IsDefined, IsIn, IsNumber, IsOptional, IsString, Matches, Max, MaxLength, Min, ValidateNested } from 'class-validator';
import { presets, stickers } from './styles';

class Sticker {
  @IsIn(stickers.map(item => item.id)) assetId!: string;
  @IsNumber() @Min(0) @Max(1) x!: number;
  @IsNumber() @Min(0) @Max(1) y!: number;
}

class Chart {
  @Matches(/^[1-9A-HJ-NP-Za-km-z]{32,44}$/) pool!: string;
  @IsIn(['base_token_price_usd', 'volume_usd.h24', 'reserve_in_usd']) metric!: string;
  @IsIn(presets.map(item => item.id)) preset!: string;
  @IsOptional() @IsArray() @ArrayMinSize(2) @ArrayMaxSize(5)
  @Matches(/^#[0-9a-f]{6}$/i, { each: true }) colors?: string[];
  @IsOptional() @IsArray() @ArrayMaxSize(12) @ValidateNested({ each: true }) @Type(() => Sticker)
  stickers?: Sticker[];
}

export class PanelSpec {
  @IsArray() @ArrayMinSize(1) @ArrayMaxSize(12) @ValidateNested({ each: true }) @Type(() => Chart)
  charts!: Chart[];
}

export class SavePanel {
  @IsString() @Matches(/\S/) @MaxLength(120) title!: string;
  @IsDefined() @ValidateNested() @Type(() => PanelSpec) spec!: PanelSpec;
}
