import { BadRequestException, ConflictException, Controller, ForbiddenException, Get, Header, Headers,
  Injectable, Module, NotFoundException, Param, Post, ServiceUnavailableException } from '@nestjs/common';
import { createHmac, createPublicKey, randomBytes, timingSafeEqual, verify } from 'node:crypto';
import { DataSource } from 'typeorm';
import bs58 from 'bs58';
import { AuthModule } from '../auth/auth.module';
import { WalletAuth } from '../auth/wallet';
import { SolanaRpcClient } from '../market/solana-rpc.client';
import { dynamicRives } from '../visualizations/dynamic-rives';
import { VISUALIZATIONS_SEED } from '../visualizations/visualizations.seed';
import settings from './catalog.json';

type Settings = { enabled: boolean; priceLamports: number | null; recipient: string | null; premiumIds: string[] };
type Order = { wallet: string; recipient: string; lamports: string; reference: string; blockhash: string;
  last_height: string; signature: string | null };
const mainnet = '5eykt4UsFv8P8NJdTREpY1vzqKqZKvdpKuc147dw2N9d';
const key = (s: string) => {
  const bytes = bs58.decode(s);
  if (bytes.length !== 32) throw new BadRequestException('Expected a Solana public key');
  return Buffer.from(bytes);
};

// A single System Program transfer. The read-only order reference binds the receipt to this pass.
export function transferMessage(order: Order) {
  const data = Buffer.alloc(12);
  data.writeUInt32LE(2);
  data.writeBigUInt64LE(BigInt(order.lamports), 4);
  return Buffer.concat([Buffer.from([1, 0, 2, 4]), key(order.wallet), key(order.recipient),
    key(order.reference), Buffer.alloc(32), key(order.blockhash), Buffer.from([1, 3, 3, 0, 1, 2, 12]), data]);
}

export function catalogSettings(enabled = process.env.CATALOG_PASS_ENABLED): Settings {
  if (!enabled) return settings;
  if (enabled !== 'true' && enabled !== 'false') throw new Error('Invalid CATALOG_PASS_ENABLED');
  return { ...settings, enabled: enabled === 'true' };
}

export function catalogPolicy(config: Settings, secret: string) {
  const ids = new Set<string>();
  const files = new Set<string>();
  if (config.enabled === false) return { ids, files };
  if (config.enabled !== true || !config.recipient || !key(config.recipient).some(Boolean) ||
      !Number.isSafeInteger(config.priceLamports) || !config.priceLamports || config.priceLamports < 1 ||
      !config.premiumIds.length || secret.length < 32) throw new Error('Incomplete catalog pass configuration');
  const assets = new Map<string, string[]>();
  for (const v of VISUALIZATIONS_SEED.filter(v => v.engine === 'rive')) {
    const id = v.id === 'pnl-smoke-table-7d-v1' ? 'pnl-smoke-table-v2' : v.id;
    assets.set(v.id, [id + '.riv', id + '-mosaic-v2.riv', v.assetUrl.split('/').pop()!].filter(Boolean));
  }
  for (const name of ['conch','reactor','lighthouse','observatory']) {
    const id = 'seeker-' + name + '-v1';
    assets.set(id, [id + '.riv', id + '-mosaic-v2.riv']);
  }
  // sync-rives-r2.sh publishes both names for each revision.
  for (const v of dynamicRives) {
    const revisions = v.previous ? [v.asset, v.previous.asset] : [v.asset];
    assets.set(v.id, revisions.flatMap(file => {
      const base = file.replace(/(?:-mosaic-v2)?\.riv$/, '');
      return [base + '.riv', base + '-mosaic-v2.riv'];
    }));
  }
  for (const id of config.premiumIds) {
    if (!assets.has(id)) throw new Error('Unknown premium Rive ' + id);
    ids.add(id);
    for (const file of assets.get(id)!) files.add(file);
  }
  for (const [id, names] of assets) {
    if (!ids.has(id) && names.some(name => files.has(name))) throw new Error('Shared premium file also used by ' + id);
  }
  return { ids, files };
}

@Injectable()
export class CatalogPass {
  readonly config: Settings = catalogSettings();
  private readonly secret = process.env.CATALOG_PASS_SECRET ?? '';
  readonly policy = catalogPolicy(this.config, this.secret);
  constructor(private readonly db: DataSource, private readonly auth: WalletAuth, private readonly rpc: SolanaRpcClient) {}

  private async identity(actor: string | null): Promise<{wallet: string; owned: boolean} | undefined> {
    if (!actor) return;
    const [row] = await this.db.query(`SELECT p.wallet, c.signature IS NOT NULL AS owned FROM profile p
      LEFT JOIN catalog_pass c ON c.wallet=p.wallet WHERE p.id=$1 AND NOT p.is_guest`, [actor]);
    if (row?.wallet && !row.wallet.startsWith('0x')) return row;
  }

  async assertCharts(actor: string, charts: { visualization?: string }[]) {
    if (charts.some(c => this.policy.ids.has(c.visualization ?? '')) && !(await this.identity(actor))?.owned)
      throw new ForbiddenException('Catalog pass required');
  }

  async assertFrame(header: string | undefined, id: string) {
    if (this.policy.ids.has(id)) await this.assertCharts(await this.auth.owner(header), [{visualization:id}]);
  }

  private mac(exp: string) {
    return createHmac('sha256', this.secret).update('rive-files:' + exp).digest('hex');
  }

  allowFile(name: string, ticket = '') {
    if (!this.policy.files.has(name)) return true;
    if (!/^[0-9]{13}[.][a-f0-9]{64}$/.test(ticket)) return false;
    const [exp, mac] = ticket.split('.');
    return Number(exp) > Date.now() && timingSafeEqual(Buffer.from(mac), Buffer.from(this.mac(exp)));
  }

  async status(header?: string) {
    if (!this.config.enabled) return {enabled:false, premiumIds:[]};
    const user = await this.identity(await this.auth.optionalOwner(header));
    const exp = String(Date.now() + 15 * 60_000);
    return { enabled:true, premiumIds:[...this.policy.ids], owned:!!user?.owned, wallet:user?.wallet,
      priceLamports:this.config.priceLamports, recipient:this.config.recipient,
      ticket:user?.owned ? exp + '.' + this.mac(exp) : undefined };
  }

  async order(header: string | undefined, quote: boolean) {
    if (!this.config.enabled) throw new NotFoundException();
    const user = await this.identity(await this.auth.owner(header));
    if (!user) throw new ForbiddenException('Connect a Solana wallet');
    if (user.owned) return {owned:true};
    const wallet = user.wallet;
    if (wallet === this.config.recipient) throw new BadRequestException('Invalid payer');
    if (await this.rpc.call<string>('getGenesisHash', []) !== mainnet) throw new ServiceUnavailableException('Mainnet required');
    return this.db.transaction(async tx => {
      await tx.query('SELECT pg_advisory_xact_lock(hashtextextended($1,0))', ['catalog-pass:' + wallet]);
      let [order]: Order[] = await tx.query('SELECT * FROM catalog_pass WHERE wallet=$1 FOR UPDATE', [wallet]);
      if (order?.signature) return {owned:true};
      if (order) {
        // Check height first so an expired quote cannot settle after the final history lookup.
        const height = await this.rpc.call<number>('getBlockHeight', [{commitment:'finalized'}]);
        const receipts = await this.rpc.call<{signature:string;err:unknown}[]>('getSignaturesForAddress',
          [order.reference, {commitment:'finalized',limit:10}]);
        for (const receipt of receipts.filter(r => r.err === null)) {
          const result = await this.rpc.call<{meta:{err:unknown};transaction:[string,string]} | null>('getTransaction',
            [receipt.signature,{encoding:'base64',commitment:'finalized',maxSupportedTransactionVersion:0}]);
          if (!result) throw new ConflictException('Receipt pending');
          const message = transferMessage(order);
          const signature = bs58.decode(receipt.signature);
          const signer = createPublicKey({
            type: 'spki', format: 'der',
            key: Buffer.concat([Buffer.from('302a300506032b6570032100','hex'),key(wallet)]),
          });
          if (!verify(null,message,signer,signature)) continue;
          const expected = Buffer.concat([Buffer.from([1]),signature,message]);
          if (result.meta?.err !== null || result.transaction[0] !== expected.toString('base64')) continue;
          await tx.query('UPDATE catalog_pass SET signature=$2, paid_at=now() WHERE wallet=$1',[wallet,receipt.signature]);
          return {owned:true};
        }
        if (receipts.length >= 10) throw new ConflictException('Receipt review required');
        if (!quote) return {owned:false, pending:height <= Number(order.last_height)};
        if (height <= Number(order.last_height)) {
          if (order.recipient !== this.config.recipient || Number(order.lamports) !== this.config.priceLamports)
            throw new ConflictException('Wait for the previous quote to expire');
          return this.quote(order);
        }
      }
      if (!quote) return {owned:false, pending:false};
      const { value } = await this.rpc.call<{value:{blockhash:string;lastValidBlockHeight:number}}>(
        'getLatestBlockhash', [{commitment:'confirmed'}]);
      [order] = await tx.query(`INSERT INTO catalog_pass(wallet,recipient,lamports,reference,blockhash,last_height)
        VALUES($1,$2,$3,$4,$5,$6) ON CONFLICT(wallet) DO UPDATE SET recipient=$2,lamports=$3,reference=$4,
        blockhash=$5,last_height=$6,created_at=now() WHERE catalog_pass.signature IS NULL RETURNING *`,
        [wallet,this.config.recipient,this.config.priceLamports,bs58.encode(randomBytes(32)),value.blockhash,value.lastValidBlockHeight]);
      return this.quote(order);
    });
  }

  private quote(order: Order) {
    return {owned:false, wallet:order.wallet, recipient:order.recipient, priceLamports:Number(order.lamports),
      transaction:Buffer.concat([Buffer.from([1]),Buffer.alloc(64),transferMessage(order)]).toString('base64')};
  }
}

@Controller('catalog-pass')
class PassController {
  constructor(private readonly pass: CatalogPass) {}
  @Get() @Header('Cache-Control','private, no-store')
  status(@Headers('authorization') auth?: string) { return this.pass.status(auth); }
  @Post('quote')
  quote(@Headers('authorization') auth?: string) { return this.pass.order(auth,true); }
  @Post('restore')
  restore(@Headers('authorization') auth?: string) { return this.pass.order(auth,false); }
  @Get('files/:name') @Header('Cache-Control','no-store')
  file(@Param('name') name: string, @Headers('x-plotrelay-pass') ticket?: string) {
    if (!this.pass.allowFile(name,ticket)) throw new ForbiddenException();
    return {allowed:true};
  }
}

@Module({imports:[AuthModule],controllers:[PassController],providers:[CatalogPass,SolanaRpcClient],exports:[CatalogPass]})
export class PassModule {}
