import { WalletAuth, WalletController } from './auth/wallet';
import { SocialController, SocialService } from './social/social';
import { TypeOrmModule } from '@nestjs/typeorm';
import { database } from './database';
import { Dashboard } from './dashboard.entity';
import { PanelsService } from './panels.service';
import {Module} from '@nestjs/common';
import {MarketModule} from './market/market.module';
import {PanelsController} from './panels.controller';
import {CatalogController} from './catalog.controller';
import { ChallengesController } from './challenges/challenges.controller';
import { ChallengesService } from './challenges/challenges.service';
import { PerksController, PerksService } from './perks/perks';
import { SolanaHoldings } from './perks/solana-holdings';
import { PaymentsController } from './payments/payments.controller';
import { PaymentsService } from './payments/payments.service';
import { PaymentGateway } from './payments/payment-gateway';
@Module({
  imports: [MarketModule, TypeOrmModule.forRoot(database.options), TypeOrmModule.forFeature([Dashboard])],
  controllers: [CatalogController, PanelsController, WalletController, SocialController, ChallengesController, PerksController, PaymentsController],
  providers: [PanelsService, WalletAuth, SocialService, ChallengesService, PerksService, SolanaHoldings, PaymentsService, PaymentGateway],
})
export class AppModule {}

