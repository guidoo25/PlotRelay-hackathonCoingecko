import 'api.dart';
import 'wallet_types.dart';

const walletAvailable = false;

Future<void> connectWallet(
  PlotRelayApi api, {
  SupportedWallet wallet = SupportedWallet.phantom,
  bool? ethereum,
}) =>
    Future.error(
      UnsupportedError('Abre PlotRelay Web para conectar ${wallet.label}.'),
    );
