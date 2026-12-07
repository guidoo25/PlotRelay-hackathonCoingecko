import { BadGatewayException, HttpException, Injectable, ServiceUnavailableException } from '@nestjs/common';

@Injectable()
export class CoinGeckoClient {
  async get(path: string, query: Record<string,string> = {}) {
    return this.request('onchain/' + path, query);
  }
  async getV3(path: string, query: Record<string,string> = {}) {
    return this.request(path, query);
  }
  async simplePrice(ids: string, currency: string) {
    return this.request('simple/price', { ids, vs_currencies: currency, include_last_updated_at: 'true' });
  }
  private async request(path: string, query: Record<string,string>) {
    const key = process.env.COINGECKO_API_KEY;
    if (!key) throw new ServiceUnavailableException('CoinGecko key is missing');
    const demo = process.env.COINGECKO_PLAN === 'demo';
    const url = new URL('/api/v3/' + path, demo ? 'https://api.coingecko.com' : 'https://pro-api.coingecko.com');
    url.search = new URLSearchParams(query).toString();
    try {
      const response = await fetch(url, {
        headers: { [demo ? 'x-cg-demo-api-key' : 'x-cg-pro-api-key']: key },
        signal: AbortSignal.timeout(8000),
      });
      if (response.status === 429) throw new HttpException('CoinGecko rate limit',429);
      if (response.status === 404) throw new HttpException('Pool not found',404);
      if (!response.ok) throw new BadGatewayException('CoinGecko request failed');
      return await response.json();
    } catch (error) {
      if (error instanceof HttpException) throw error;
      throw new BadGatewayException('CoinGecko unavailable');
    }
  }
}
