import { Controller, Get, Module, Param, Query } from '@nestjs/common';
import { IsIn, IsOptional, IsString, Length, Matches } from 'class-validator';
import { CoinGeckoClient } from './coingecko.client';

const poolPattern = '[1-9A-HJ-NP-Za-km-z]{32,44}';
class Pool { @Matches(new RegExp('^'+poolPattern+'$')) address!: string; }
class Compare { @Matches(new RegExp('^'+poolPattern+'(,'+poolPattern+'){0,11}$')) addresses!: string; }
class Search { @IsString() @Length(1,100) q!: string; }
class Period { @IsOptional() @IsIn(['minute','hour','day']) timeframe?: string; }

@Controller('market')
class MarketController {
  constructor(private readonly client: CoinGeckoClient) {}
  @Get('pools') pools() { return this.client.get('networks/solana/pools'); }
  @Get('search') search(@Query() query: Search) {
    return this.client.get('search/pools',{ network:'solana', query:query.q });
  }
  @Get('compare') compare(@Query() query: Compare) {
    return this.client.get('networks/solana/pools/multi/'+query.addresses);
  }
  @Get('pools/:address/ohlcv') candles(@Param() pool: Pool,@Query() query: Period) {
    return this.client.get('networks/solana/pools/'+pool.address+'/ohlcv/'+(query.timeframe || 'hour'),
      { aggregate:'1', limit:'168', currency:'usd', token:'base' });
  }
}
@Module({controllers:[MarketController],providers:[CoinGeckoClient]})
export class MarketModule {}
