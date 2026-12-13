// CoinGecko returns "no", "yes" or a Solana authority address, depending on the token.
export function authority(value: unknown): boolean | null {
  if (typeof value === 'boolean') return value;
  if (typeof value !== 'string') return null;
  const text = value.trim();
  if (/^(no|false|revoked|disabled)$/i.test(text)) return false;
  if (/^(yes|true|active)$/i.test(text) || /^[1-9A-HJ-NP-Za-km-z]{32,44}$/.test(text)) return true;
  return null;
}

export function topTen(holders?: { distribution_percentage?: {top_10?: unknown}; top_10_holders_percentage?: unknown }) {
  const value = holders?.distribution_percentage?.top_10 ?? holders?.top_10_holders_percentage;
  if (typeof value !== 'number' && (typeof value !== 'string' || !value.trim())) return null;
  const n = Number(value);
  return n >= 0 && n <= 100 ? n : null;
}
