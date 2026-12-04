import { Body, Controller, Get, Headers, Param, ParseUUIDPipe, Post } from '@nestjs/common';
import { WalletAuth } from '../auth/wallet';
import { ConfirmPayment, CreatePayment, ExecuteSwap, QuotePayment } from './payment.dto';
import { PaymentsService } from './payments.service';

@Controller('payments')
export class PaymentsController {
  constructor(private readonly payments: PaymentsService, private readonly auth: WalletAuth) {}

  @Post()
  async create(@Body() input: CreatePayment, @Headers('authorization') header?: string) {
    return this.payments.create(input, await this.auth.owner(header));
  }
  @Get(':id')
  read(@Param('id', ParseUUIDPipe) id: string) { return this.payments.read(id); }

  @Post(':id/confirm')
  confirm(@Param('id', ParseUUIDPipe) id: string, @Body() input: ConfirmPayment) {
    return this.payments.confirm(id, input.signature);
  }
  @Post(':id/swap')
  async quote(@Param('id', ParseUUIDPipe) id: string, @Body() input: QuotePayment,
    @Headers('authorization') header?: string) {
    return this.payments.quote(id, await this.auth.owner(header), input);
  }
  @Post(':id/swap/execute')
  async execute(@Param('id', ParseUUIDPipe) id: string, @Body() input: ExecuteSwap,
    @Headers('authorization') header?: string) {
    return this.payments.execute(id, await this.auth.owner(header), input);
  }
}
