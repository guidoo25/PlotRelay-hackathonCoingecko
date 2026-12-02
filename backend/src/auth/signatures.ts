import { BadRequestException } from '@nestjs/common';
import { createPublicKey, verify } from 'node:crypto';
import bs58 from 'bs58';
import { getAddress, verifyMessage } from 'ethers';

export function canonicalWallet(address: string): string {
  try {
    if (address.startsWith('0x')) return getAddress(address);
    if (bs58.decode(address).length === 32) return address;
  } catch { /* Return a uniform validation error for malformed addresses. */ }
  throw new BadRequestException('Invalid wallet address');
}

export function signedBy(address: string, message: string, signature: string): boolean {
  try {
    if (address.startsWith('0x')) return verifyMessage(message, signature) === address;
    const key = createPublicKey({
      type: 'spki', format: 'der',
      key: Buffer.concat([Buffer.from('302a300506032b6570032100','hex'), bs58.decode(address)]),
    });
    return verify(null, Buffer.from(message), key, Buffer.from(signature,'base64'));
  } catch { return false; }
}
