import { IsDateString, IsOptional, Matches, MaxLength } from 'class-validator';

export class CreatePerk {
  @Matches(/\S/) @MaxLength(120) merchantName!: string;
  @Matches(/\S/) @MaxLength(120) title!: string;
  @Matches(/\S/) @MaxLength(1000) benefit!: string;
  @Matches(/^[1-9A-HJ-NP-Za-km-z]{32,44}$/) tokenMint!: string;
  @Matches(/^[A-Za-z0-9._-]{1,24}$/) tokenSymbol!: string;
  // Decimal strings preserve exact quantities without floating point rounding.
  @Matches(/^(?:0|[1-9]\d{0,19})(?:\.\d{1,18})?$/) minimumBalance!: string;
  @IsDateString({ strict: true }) startsAt!: string;
  @IsDateString({ strict: true }) endsAt!: string;
}

export class PerkPage {
  @IsOptional() @Matches(/^\d{1,6}$/) offset?: string;
}
