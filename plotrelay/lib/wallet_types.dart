enum SupportedWallet {
  phantom('phantom', 'Phantom', 'Solana · Ed25519', false),
  solflare('solflare', 'Solflare', 'Solana · Ed25519', false),
  backpack('backpack', 'Backpack', 'Solana · Ed25519', false),
  metamask('metamask', 'MetaMask', 'Ethereum / EVM', true),
  coinbase('coinbase', 'Coinbase Wallet', 'Ethereum / EVM', true);

  const SupportedWallet(this.id, this.label, this.networkLabel, this.isEthereum);

  final String id;
  final String label;
  final String networkLabel;
  final bool isEthereum;
}
