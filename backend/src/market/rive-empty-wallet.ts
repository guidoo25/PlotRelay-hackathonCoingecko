// Published Android Rive bindings reject an empty items array. Adapt only HTTP
// widget responses, never the wallet model used for analysis or recommendations.
export function forWalletRive<T extends { items: readonly unknown[] }>(snapshot: T) {
  if (snapshot.items.length !== 0 || ('emptyWallet' in snapshot && snapshot.emptyWallet !== true)) return snapshot;
  return {
    ...snapshot,
    emptyWallet: true,
    items: [{
      placeholder: true,
      symbol: '—',
      valueUsd: 0,
      weightPct: 0,
      h24: 0,
      liquidityHealth: 0,
      // Whale Lake / Bridge use 3 for an unavailable concentration.
      state: 3,
    }],
  };
}
