import 'api.dart';

const walletAvailable = false;
Future<void> connectWallet(PlotRelayApi api, {required bool ethereum}) =>
    Future.error(
      UnsupportedError('Abre PlotRelay Web para conectar tu wallet.'),
    );
