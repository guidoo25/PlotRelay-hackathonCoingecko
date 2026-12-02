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
@Module({
  imports: [MarketModule, TypeOrmModule.forRoot(database.options), TypeOrmModule.forFeature([Dashboard])],
  controllers: [CatalogController, PanelsController, WalletController, SocialController], providers: [PanelsService, WalletAuth, SocialService],
})
export class AppModule {}

