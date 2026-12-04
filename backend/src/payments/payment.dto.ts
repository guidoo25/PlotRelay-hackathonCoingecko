import { IsIn, IsUUID, Matches, MaxLength } from 'class-validator';

export class CreatePayment {
  @IsUUID() idempotencyKey!: string;
  @Matches(/\S/) @MaxLength(100) label!: string;
  @Matches(/^(?:0|[1-9]\d{0,5})(?:\.\d{1,2})?$/) amount!: string;
  @IsIn(['usd', 'eur', 'gbp', 'cad', 'aud', 'myr', 'ngn', 'php']) currency!: string;
}
export class ConfirmPayment {
  @Matches(/^[1-9A-HJ-NP-Za-km-z]{64,88}$/) signature!: string;
}
export class QuotePayment {
  @Matches(/^[1-9A-HJ-NP-Za-km-z]{32,44}$/) inputMint!: string;
  @Matches(/^[1-9]\d{0,18}$/) amountRaw!: string;
}
export class ExecuteSwap {
  @IsUUID() swapId!: string;
  @Matches(/^[A-Za-z0-9+/]+={0,2}$/) @MaxLength(5000) signedTransaction!: string;
}
