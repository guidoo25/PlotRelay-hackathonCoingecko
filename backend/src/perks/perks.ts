import { BadRequestException, Body, Controller, Get, Headers, Injectable, NotFoundException,
  Param, ParseUUIDPipe, Post, Put, Query } from '@nestjs/common';
import { DataSource } from 'typeorm';
import { WalletAuth } from '../auth/wallet';
import { canonicalWallet } from '../auth/signatures';
import { CreatePerk, PerkPage } from './perks.dto';
import { qualifies, SolanaHoldings } from './solana-holdings';

const fields = `id, creator_id AS "creatorId", merchant_name AS "merchantName", title, benefit,
  token_mint AS "tokenMint", token_symbol AS "tokenSymbol", minimum_balance AS "minimumBalance",
  starts_at AS "startsAt", ends_at AS "endsAt", closed_at AS "closedAt", created_at AS "createdAt",
  (closed_at IS NULL AND starts_at <= now() AND ends_at > now()) AS active`;

@Injectable()
export class PerksService {
  constructor(private readonly db: DataSource, private readonly holdings: SolanaHoldings) {}

  async create(input: CreatePerk, creator: string) {
    if (input.tokenMint.startsWith('0x')) throw new BadRequestException('A Solana mint is required');
    canonicalWallet(input.tokenMint);
    if (BigInt(input.minimumBalance.replace('.', '')) === 0n) {
      throw new BadRequestException('Minimum balance must be positive');
    }
    if (new Date(input.endsAt).getTime() <= Math.max(Date.now(), new Date(input.startsAt).getTime())) {
      throw new BadRequestException('Campaign must end in the future and after its start');
    }
    const [perk] = await this.db.query(`INSERT INTO token_perk
      (creator_id, merchant_name, title, benefit, token_mint, token_symbol, minimum_balance, starts_at, ends_at)
      VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9) RETURNING ${fields}`,
      [creator, input.merchantName.trim(), input.title.trim(), input.benefit.trim(), input.tokenMint,
        input.tokenSymbol, input.minimumBalance, input.startsAt, input.endsAt]);
    return perk;
  }

  async browse(page: PerkPage) {
    return this.db.query(`SELECT ${fields} FROM token_perk
      WHERE closed_at IS NULL AND ends_at > now()
      ORDER BY created_at DESC, id LIMIT 50 OFFSET $1`, [Number(page.offset || 0)]);
  }

  async read(id: string) {
    const [perk] = await this.db.query(`SELECT ${fields} FROM token_perk WHERE id=$1`, [id]);
    if (!perk) throw new NotFoundException('Campaign not found');
    return perk;
  }

  async eligibility(id: string, actor: string) {
    let perk = await this.read(id);
    const [profile] = await this.db.query('SELECT wallet FROM profile WHERE id=$1', [actor]);
    if (!profile?.wallet || profile.wallet.startsWith('0x')) throw new BadRequestException('Connect a Solana wallet');
    if (!perk.active) return { campaignId: id, eligible: false, reason: 'campaign_inactive' };
    const balance = await this.holdings.balance(profile.wallet, perk.tokenMint);
    // Recheck campaign state after the external request, which may cross its deadline.
    perk = await this.read(id);
    const eligible = perk.active && qualifies(balance.amount, balance.decimals, perk.minimumBalance);
    return {
      campaignId: id, wallet: profile.wallet, eligible,
      reason: !perk.active ? 'campaign_inactive' : eligible ? 'holding_requirement_met' : 'insufficient_balance',
      tokenMint: perk.tokenMint, minimumBalance: perk.minimumBalance,
      balanceRaw: balance.amount.toString(), decimals: balance.decimals,
      slot: balance.slot, checkedAt: new Date().toISOString(),
      benefit: perk.benefit,
    };
  }

  async close(id: string, actor: string) {
    const [rows] = await this.db.query(`UPDATE token_perk SET closed_at=COALESCE(closed_at, now())
      WHERE id=$1 AND creator_id=$2 RETURNING ${fields}`, [id, actor]);
    if (!rows.length) throw new NotFoundException('Owned campaign not found');
    return rows[0];
  }
}

@Controller('perks')
export class PerksController {
  constructor(private readonly perks: PerksService, private readonly auth: WalletAuth) {}

  @Post()
  async create(@Body() input: CreatePerk, @Headers('authorization') header?: string) {
    return this.perks.create(input, await this.auth.owner(header));
  }

  @Get()
  browse(@Query() page: PerkPage) { return this.perks.browse(page); }

  @Get(':id')
  read(@Param('id', ParseUUIDPipe) id: string) { return this.perks.read(id); }

  @Get(':id/eligibility')
  async eligibility(@Param('id', ParseUUIDPipe) id: string, @Headers('authorization') header?: string) {
    return this.perks.eligibility(id, await this.auth.owner(header));
  }

  @Put(':id/close')
  async close(@Param('id', ParseUUIDPipe) id: string, @Headers('authorization') header?: string) {
    return this.perks.close(id, await this.auth.owner(header));
  }
}
