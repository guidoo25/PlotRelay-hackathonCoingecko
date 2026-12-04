import {
  IsDateString, IsIn, IsNumber, IsOptional, IsString, IsUrl, IsUUID,
  Matches, Max, MaxLength, Min, IsArray, ArrayMinSize, ArrayMaxSize, ArrayUnique, ValidateNested,
} from 'class-validator';
import { Type } from 'class-transformer';

export class TrackedHolding {
  @Matches(/^[1-9A-HJ-NP-Za-km-z]{32,44}$/) pool!: string;
  @IsNumber({ maxDecimalPlaces: 12 }) @Min(0.000000000001) @Max(1_000_000_000_000)
  quantity!: number;
}

export class RefreshValuation {
  @IsUUID() idempotencyKey!: string;
}

export class TrackHoldings extends RefreshValuation {
  @IsArray() @ArrayMinSize(1) @ArrayMaxSize(12) @ArrayUnique((item: TrackedHolding) => item.pool)
  @ValidateNested({ each: true }) @Type(() => TrackedHolding)
  holdings!: TrackedHolding[];
}

export class CreateChallenge {
  @IsString() @Matches(/\S/) @MaxLength(120) title!: string;
  @IsOptional() @IsString() @MaxLength(1500) description?: string;
  @IsNumber({ maxDecimalPlaces: 2 }) @Min(0.01) @Max(1_000_000_000)
  targetAmountUsd!: number;
  @IsOptional() @IsUrl({ protocols: ['https', 'http'], require_protocol: true }) @MaxLength(2048)
  productUrl?: string;
  @IsOptional() @IsDateString({ strict: true }) endsAt?: string;
}

export class JoinChallenge {
  @IsUUID() dashboardId!: string;
  @IsNumber({ maxDecimalPlaces: 2 }) @Min(0) @Max(1_000_000_000)
  initialCapitalUsd!: number;
}

export class ChallengeCheckin {
  @IsUUID() idempotencyKey!: string;
  @IsNumber({ maxDecimalPlaces: 2 }) @Min(0) @Max(1_000_000_000)
  currentBalanceUsd!: number;
  // Cumulative deposits minus withdrawals since joining, excluding initial capital.
  @IsNumber({ maxDecimalPlaces: 2 }) @Min(-1_000_000_000) @Max(1_000_000_000)
  netContributionsUsd!: number;
  @IsOptional() @IsString() @MaxLength(1500) note?: string;
}

export class ChallengeBrowse {
  @IsOptional() @IsString() @MaxLength(100) q?: string;
  @IsOptional() @IsIn(['all', 'mine']) scope?: string;
  @IsOptional() @Matches(/^\d{1,6}$/) offset?: string;
}

export class ChallengePage {
  @IsOptional() @Matches(/^\d{1,6}$/) offset?: string;
}

export class ChallengeLeaderboard extends ChallengePage {
  @IsOptional() @IsIn(['progress', 'profit']) sort?: 'progress' | 'profit';
}
