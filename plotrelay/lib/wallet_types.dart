enum SupportedWallet {
  phantom(
    'phantom',
    'Phantom',
    'Solana · Ed25519',
    false,
    'assets/wallets-icons/images.png',
  ),
  solflare(
    'solflare',
    'Solflare',
    'Solana · Ed25519',
    false,
    'assets/wallets-icons/Copia de images 2.png',
  ),
  metamask(
    'metamask',
    'MetaMask',
    'Ethereum / EVM',
    true,
    'assets/wallets-icons/Copia de images.png',
  ),
  backpack(
    'backpack',
    'Backpack',
    'Solana · Ed25519',
    false,
    'assets/wallets-icons/backpack.png',
  ),
  coinbase(
    'coinbase',
    'Coinbase Wallet',
    'Ethereum / EVM',
    true,
    'assets/wallets-icons/coinbase.png',
  );

  const SupportedWallet(
    this.id,
    this.label,
    this.networkLabel,
    this.isEthereum,
    this.assetPath,
  );

  final String id;
  final String label;
  final String networkLabel;
  final bool isEthereum;
  final String assetPath;
}
