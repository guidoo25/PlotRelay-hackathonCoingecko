import { Global, Module } from '@nestjs/common';
import { MarketModule } from '../market/market.module';
import { WidgetAlertsService } from './widget-alerts.service';
import { AuthModule } from '../auth/auth.module';
import { NotificationsController } from './notifications.controller';
import { NotificationsService } from './notifications.service';

@Global()
@Module({
  imports: [AuthModule, MarketModule],
  controllers: [NotificationsController],
  providers: [NotificationsService, WidgetAlertsService],
  exports: [NotificationsService],
})
export class NotificationsModule {}
