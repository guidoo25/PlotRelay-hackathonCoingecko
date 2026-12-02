import 'dart:convert';
import 'dart:js_interop';
import 'dart:js_interop_unsafe';
import 'dart:typed_data';

import 'api.dart';

const walletAvailable = true;
extension type SolanaProvider(JSObject _) implements JSObject {
  external JSPromise<JSObject> connect();
  external JSPromise<JSObject> signMessage(JSUint8Array message);
}
extension type EthereumProvider(JSObject _) implements JSObject {
  external JSPromise<JSAny?> request(JSObject args);
}

Future<void> connectWallet(PlotRelayApi api, {required bool ethereum}) async {
  if (!ethereum) {
    final phantom = globalContext.getProperty<JSObject?>('phantom'.toJS);
    final provider = phantom?.getProperty<JSObject?>('solana'.toJS);
    if (provider == null) {
      throw StateError('Instala Phantom en este navegador.');
    }
    final solana = SolanaProvider(provider);
    final account = await solana.connect().toDart;
    final key = account.getProperty<JSObject>('publicKey'.toJS);
    final address = key.callMethod<JSString>('toBase58'.toJS).toDart;
    await api.authenticate(address, (message) async {
      final result = await solana
          .signMessage(Uint8List.fromList(utf8.encode(message)).toJS)
          .toDart;
      return base64Encode(
        result.getProperty<JSUint8Array>('signature'.toJS).toDart,
      );
    });
    return;
  }
  final provider = globalContext.getProperty<JSObject?>('ethereum'.toJS);
  final injected = provider?.getProperty<JSArray<JSObject>?>('providers'.toJS);
  final candidates = injected?.toDart ?? [?provider];
  final metaMask = candidates
      .where(
        (item) =>
            item.getProperty<JSBoolean?>('isMetaMask'.toJS)?.toDart ?? false,
      )
      .firstOrNull;
  if (metaMask == null) throw StateError('Instala MetaMask en este navegador.');
  final client = EthereumProvider(metaMask);
  final accounts =
      await client
              .request({'method': 'eth_requestAccounts'}.jsify() as JSObject)
              .toDart
          as JSArray<JSString>;
  final address = accounts.toDart.first.toDart;
  await api.authenticate(address, (message) async {
    final hex = utf8
        .encode(message)
        .map((byte) => byte.toRadixString(16).padLeft(2, '0'))
        .join();
    final args =
        {
              'method': 'personal_sign',
              'params': ['0x$hex', address],
            }.jsify()
            as JSObject;
    return (await client.request(args).toDart as JSString).toDart;
  });
}
