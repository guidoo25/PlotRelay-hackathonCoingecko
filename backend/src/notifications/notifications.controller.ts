import {
  Body,
  Controller,
  Delete,
  ForbiddenException,
  Get,
  Headers,
  Post,
  Put,
  Req,
} from '@nestjs/common';
import { IsBoolean, IsObject, IsOptional, IsString, Length, MaxLength } from 'class-validator';
import type { Request } from 'express';
import { WalletAuth } from '../auth/wallet';
import { NotificationsService } from './notifications.service';

class NotificationPreferencesDto {
  @IsOptional()
  @IsBoolean()
  general?: boolean;

  @IsOptional()
  @IsBoolean()
  priceTargets?: boolean;

  @IsOptional()
  @IsBoolean()
  newsFlash?: boolean;

  @IsOptional()
  @IsBoolean()
  tokenMoves?: boolean;
}

class RegisterFcmTokenDto {
  @IsString()
  @Length(20, 512)
  token!: string;

  @IsOptional()
  @IsString()
  @MaxLength(32)
  platform?: string;
}

class BroadcastDto {
  @IsString()
  @Length(1, 120)
  title!: string;

  @IsString()
  @Length(1, 500)
  body!: string;

  @IsOptional()
  @IsObject()
  data?: Record<string, string>;
}

@Controller('notifications')
export class NotificationsController {
  constructor(
    private readonly notifications: NotificationsService,
    private readonly auth: WalletAuth,
  ) {}

  @Post('token')
  async register(
    @Body() input: RegisterFcmTokenDto,
    @Headers('authorization') header?: string,
  ) {
    const profileId = await this.auth.optionalOwner(header);
    return this.notifications.registerToken(
      profileId,
      input.token.trim(),
      input.platform || 'android',
    );
  }

  @Delete('token')
  async unregister(
    @Body() input: RegisterFcmTokenDto,
    @Headers('authorization') header?: string,
  ) {
    const profileId = await this.auth.owner(header);
    return this.notifications.unregisterToken(profileId, input.token.trim());
  }

  @Get('preferences')
  async preferences(@Headers('authorization') header?: string) {
    const profileId = await this.auth.owner(header);
    return this.notifications.getPreferences(profileId);
  }

  @Put('preferences')
  async updatePreferences(
    @Body() input: NotificationPreferencesDto,
    @Headers('authorization') header?: string,
  ) {
    const profileId = await this.auth.owner(header);
    return this.notifications.updatePreferences(profileId, input);
  }

  @Get('tokens/count')
  async count(@Headers('x-admin-token') adminToken: string | undefined, @Req() req: Request) {
    this.assertAdminOrLocal(adminToken, req);
    const tokens = await this.notifications.allRegisteredTokens();
    return { count: tokens.length };
  }

  @Post('broadcast')
  async broadcast(
    @Body() input: BroadcastDto,
    @Headers('x-admin-token') adminToken: string | undefined,
    @Req() req: Request,
  ) {
    this.assertAdminOrLocal(adminToken, req);
    const cleanData: Record<string, string> = {};
    if (input.data) {
      for (const [k, v] of Object.entries(input.data)) {
        cleanData[String(k)] = String(v);
      }
    }
    return this.notifications.sendToAll(input.title, input.body, cleanData);
  }

  private assertAdminOrLocal(token: string | undefined, req: Request) {
    const expected = (
      process.env.PLOTRELAY_ADMIN_TOKEN ||
      process.env.PLOTRELAY_APP_KEY ||
      ''
    ).trim();
    if (expected && token === expected) return;
    const ip = req.ip || req.socket.remoteAddress || '';
    if (ip === '127.0.0.1' || ip === '::1' || ip === '::ffff:127.0.0.1') return;
    throw new ForbiddenException('Admin token required');
  }
}
