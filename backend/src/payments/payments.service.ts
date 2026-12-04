import { BadGatewayException, BadRequestException, ConflictException, Injectable, NotFoundException } from '@nestjs/common';
import { address } from '@solana/kit';
import bs58 from 'bs58';
import { randomBytes } from 'node:crypto';
import { DataSource } from 'typeorm';
import BigNumber from 'bignumber.js';
import { CoinGeckoClient } from '../market/coingecko.client';
import { CreatePayment, ExecuteSwap, QuotePayment } from './payment.dto';
import { PaymentGateway } from './payment-gateway';

@Injectable()
export class PaymentsService {
  constructor(private readonly db: DataSource, private readonly market: CoinGeckoClient,
    private readonly gateway: PaymentGateway) {}

  private async wallet(actor: string) {
    const [profile] = await this.db.query('SELECT wallet FROM profile WHERE id=$1', [actor]);
    try { return address(profile?.wallet); }
    catch { throw new BadRequestException('Connect a Solana wallet'); }
  }
  private async order(id: string) {
    const [order] = await this.db.query('SELECT * FROM payment_order WHERE id=$1', [id]);
    if (!order) throw new NotFoundException('Payment order not found');
    return order;
  }
  private open(order: any) {
    if (order.signature) throw new ConflictException('Order already paid');
    if (new Date(order.expires_at).getTime() <= Date.now()) throw new ConflictException('Order expired');
    if (order.network !== this.gateway.network()) throw new ConflictException('Payment network has changed');
  }
  private view(order: any) {
    return { id: order.id, label: order.label, recipient: order.recipient,
      amount: order.fiat_amount, currency: order.currency, usdcAmountRaw: order.usdc_raw,
      network: order.network, mint: order.mint, reference: order.reference,
      exchangeRate: order.exchange_rate, expiresAt: order.expires_at,
      status: order.signature ? 'paid' : new Date(order.expires_at).getTime() <= Date.now() ? 'expired' : 'pending',
      signature: order.signature, paidAt: order.paid_at, solanaPayUrl: this.gateway.url(order) };
  }

  async create(input: CreatePayment, actor: string) {
    const amount = new BigNumber(input.amount);
    if (!amount.isPositive()) throw new BadRequestException('Amount must be positive');
    const recipient = await this.wallet(actor);
    return this.db.transaction(async tx => {
      // Serialize retries before requesting a new exchange rate.
      await tx.query('SELECT pg_advisory_xact_lock(hashtextextended($1,0))', [actor + input.idempotencyKey]);
      const [existing] = await tx.query('SELECT * FROM payment_order WHERE creator_id=$1 AND idempotency_key=$2',
        [actor, input.idempotencyKey]);
      if (existing) {
        if (existing.fiat_amount !== amount.toFixed() || existing.currency !== input.currency || existing.label !== input.label.trim()) {
          throw new ConflictException('Idempotency key used for another purchase');
        }
        return this.view(existing);
      }
      const prices = await this.market.simplePrice('usd-coin', input.currency) as any;
      const price = prices?.['usd-coin'];
      const rate = new BigNumber(price?.[input.currency] ?? NaN);
      const age = Date.now() / 1000 - price?.last_updated_at;
      if (!rate.isFinite() || !rate.isPositive() || !Number.isFinite(age) || age > 600 || age < -60) {
        throw new BadGatewayException('Fresh USDC exchange rate unavailable');
      }
      const raw = amount.div(rate).times(1e6).integerValue(BigNumber.ROUND_CEIL);
      if (raw.gt('9007199254740991')) throw new BadRequestException('Payment amount too large');
      const [order] = await tx.query(`INSERT INTO payment_order
        (creator_id,idempotency_key,recipient,label,fiat_amount,currency,usdc_raw,network,mint,reference,exchange_rate,expires_at)
        VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,now()+interval '15 minutes') RETURNING *`,
        [actor,input.idempotencyKey,recipient,input.label.trim(),amount.toFixed(),input.currency,raw.toFixed(),
          this.gateway.network(),this.gateway.mint(),bs58.encode(randomBytes(32)),
          { source: 'CoinGecko', usdcPrice: rate.toFixed(), currency: input.currency, updatedAt: price.last_updated_at }]);
      return this.view(order);
    });
  }

  async read(id: string) { return this.view(await this.order(id)); }

  async confirm(id: string, txSignature: string) {
    const order = await this.order(id);
    if (order.signature) {
      if (order.signature !== txSignature) throw new ConflictException('Order already paid with another transaction');
      return this.view(order);
    }
    const paidAt = await this.gateway.verify(order, txSignature);
    try {
      const [rows] = await this.db.query(`UPDATE payment_order SET signature=$2,paid_at=$3
        WHERE id=$1 AND signature IS NULL RETURNING *`, [id, txSignature, paidAt]);
      if (rows.length) return this.view(rows[0]);
      const current = await this.order(id);
      if (current.signature !== txSignature) throw new ConflictException('Order already paid');
      return this.view(current);
    } catch (error) {
      if ((error as { code?: string }).code === '23505') throw new ConflictException('Transaction already used');
      throw error;
    }
  }

  async quote(id: string, actor: string, input: QuotePayment) {
    const order = await this.order(id);
    this.open(order);
    if (order.network !== 'mainnet-beta') throw new BadRequestException('Jupiter swaps require mainnet-beta');
    try { address(input.inputMint); } catch { throw new BadRequestException('Invalid input mint'); }
    if (input.inputMint === order.mint) throw new BadRequestException('Use the Solana Pay URL for USDC payments');
    const taker = await this.wallet(actor);
    const quote = await this.gateway.jupiter('order?' + new URLSearchParams({ inputMint: input.inputMint,
      outputMint: order.mint, amount: input.amountRaw, taker }));
    if (!quote.transaction || typeof quote.requestId !== 'string' || !/^\d+$/.test(quote.outAmount)
      || quote.inAmount !== input.amountRaw) throw new BadGatewayException('No executable swap quote');
    if (BigInt(quote.outAmount) < BigInt(order.usdc_raw)) throw new BadRequestException('Quoted USDC is insufficient for this purchase');
    const [swap] = await this.db.query(`INSERT INTO payment_swap
      (order_id,actor_id,request_id,transaction,quote,expires_at)
      VALUES ($1,$2,$3,$4,$5,LEAST($6::timestamptz,now()+interval '30 seconds')) RETURNING id,expires_at`,
      [id,actor,quote.requestId,quote.transaction,quote,order.expires_at]);
    return { swapId: swap.id, expiresAt: swap.expires_at, quote,
      settlement: 'swap_to_own_wallet_then_pay', requiredUsdcRaw: order.usdc_raw,
      warning: 'Swap and merchant payment require separate approvals. Output may change with slippage.' };
  }

  async execute(id: string, actor: string, input: ExecuteSwap) {
    const order = await this.order(id);
    this.open(order);
    const [swap] = await this.db.query('SELECT * FROM payment_swap WHERE id=$1 AND order_id=$2 AND actor_id=$3',
      [input.swapId,id,actor]);
    if (!swap) throw new NotFoundException('Swap not found');
    if (new Date(swap.expires_at).getTime() <= Date.now()) throw new ConflictException('Swap quote expired');
    if (!this.gateway.sameMessage(swap.transaction,input.signedTransaction)) throw new BadRequestException('Signed transaction differs from quote');
    const result = await this.gateway.jupiter('execute', { method: 'POST',
      body: JSON.stringify({ requestId: swap.request_id, signedTransaction: input.signedTransaction }) });
    return { result, payment: this.view(order), nextStep: 'Pay the merchant using solanaPayUrl after the swap succeeds' };
  }
}
