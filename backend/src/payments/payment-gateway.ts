import { BadGatewayException, ConflictException, Injectable, ServiceUnavailableException } from '@nestjs/common';
import { address, createSolanaRpc, getTransactionDecoder, signature } from '@solana/kit';
import { encodeURL, validateTransfer, ValidateTransferError } from '@solana/pay';
import BigNumber from 'bignumber.js';

export const MAINNET_USDC = 'EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v';
export const DEVNET_USDC = '4zMMC9srt5Ri5X14GAgXhaHii3GnPAEERYPJgZJDncDU';

export function paymentFields(order: any) {
  return { recipient: address(order.recipient), splToken: address(order.mint),
    amount: new BigNumber(order.usdc_raw).div(1e6).toNumber(),
    reference: address(order.reference), memo: order.id };
}

@Injectable()
export class PaymentGateway {
  network() {
    const network = process.env.SOLANA_NETWORK || 'devnet';
    if (!['devnet', 'mainnet-beta'].includes(network)) throw new ServiceUnavailableException('Invalid payment network');
    return network;
  }
  mint() { return this.network() === 'devnet' ? DEVNET_USDC : MAINNET_USDC; }
  url(order: any) { return encodeURL({ ...paymentFields(order), label: order.label }).toString(); }

  async verify(order: any, txSignature: string) {
    if (order.network !== this.network()) throw new ConflictException('Payment network has changed');
    const endpoint = process.env.SOLANA_PAYMENT_RPC_URL ||
      (order.network === 'devnet' ? 'https://api.devnet.solana.com' : 'https://api.mainnet-beta.solana.com');
    try {
      const rpc = createSolanaRpc(endpoint);
      const result = await validateTransfer(rpc, signature(txSignature), paymentFields(order), { commitment: 'finalized' });
      if (!result.blockTime) throw new ConflictException('Payment timestamp unavailable');
      const paidAt = new Date(Number(result.blockTime) * 1000);
      if (paidAt > new Date(order.expires_at) || paidAt < new Date(order.created_at.getTime() - 60000)) {
        throw new ConflictException('Payment is outside the order window');
      }
      return paidAt;
    } catch (error) {
      if (error instanceof ConflictException) throw error;
      if (error instanceof ValidateTransferError) throw new ConflictException('Payment is not finalized or does not match this order');
      throw new BadGatewayException('Solana payment verification unavailable');
    }
  }

  async jupiter(path: string, options?: RequestInit) {
    try {
      const response = await fetch('https://api.jup.ag/swap/v2/' + path, {
        ...options, headers: { 'content-type': 'application/json',
          ...(process.env.JUPITER_API_KEY ? { 'x-api-key': process.env.JUPITER_API_KEY } : {}) },
        signal: AbortSignal.timeout(12000),
      });
      if (!response.ok) throw new Error('Jupiter HTTP error');
      return await response.json() as any;
    } catch { throw new BadGatewayException('Jupiter unavailable or no route for this amount'); }
  }

  sameMessage(original: string, signed: string) {
    try {
      const decoder = getTransactionDecoder();
      const a = decoder.decode(Buffer.from(original, 'base64'));
      const b = decoder.decode(Buffer.from(signed, 'base64'));
      return Buffer.from(a.messageBytes).equals(Buffer.from(b.messageBytes));
    } catch { return false; }
  }
}
