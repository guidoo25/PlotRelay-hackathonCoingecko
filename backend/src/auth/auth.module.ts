import { Module } from '@nestjs/common';
import { MarketAuthGuard, WalletAuth, WalletController } from './wallet';

@Module({
  controllers: [WalletController],
  providers: [WalletAuth, MarketAuthGuard],
  exports: [WalletAuth, MarketAuthGuard],
})
export class AuthModule {}
