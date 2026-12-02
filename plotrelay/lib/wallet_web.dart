import 'dart:convert';
import 'dart:js_interop';
import 'dart:js_interop_unsafe';
import 'dart:typed_data';

import 'api.dart';
import 'wallet_types.dart';

const walletAvailable = true;

extension type SolanaProvider(JSObject _) implements JSObject {
  external JSPromise<JSObject> connect();
  external JSPromise<JSObject> signMessage(JSUint8Array message);
}

extension type EthereumProvider(JSObject _) implements JSObject {
  external JSPromise<JSAny?> request(JSObject args);
}

JSObject? _findSolanaProvider(SupportedWallet wallet) {
  switch (wallet) {
    case SupportedWallet.phantom:
      final phantom = globalContext.getProperty<JSObject?>('phantom'.toJS);
      return phantom?.getProperty<JSObject?>('solana'.toJS);
    case SupportedWallet.solflare:
      return globalContext.getProperty<JSObject?>('solflare'.toJS);
    case SupportedWallet.backpack:
      final backpack = globalContext.getProperty<JSObject?>('backpack'.toJS);
      return backpack?.getProperty<JSObject?>('solana'.toJS) ?? backpack;
    default:
      return null;
  }
}

JSObject? _findEvmProvider(SupportedWallet wallet) {
  final provider = globalContext.getProperty<JSObject?>('ethereum'.toJS);
  if (provider == null) return null;
  final injected = provider.getProperty<JSArray<JSObject>?>('providers'.toJS);
  final candidates = injected?.toDart ?? [provider];
  final flag = switch (wallet) {
    SupportedWallet.metamask => 'isMetaMask',
    SupportedWallet.coinbase => 'isCoinbaseWallet',
    _ => 'isMetaMask',
  };
  return candidates
      .where(
        (item) => item.getProperty<JSBoolean?>(flag.toJS)?.toDart ?? false,
      )
      .firstOrNull;
}

Future<void> connectWallet(
  PlotRelayApi api, {
  SupportedWallet wallet = SupportedWallet.phantom,
  bool? ethereum,
}) async {
  final useEthereum = ethereum ?? wallet.isEthereum;
  final targetWallet = ethereum == true && !wallet.isEthereum
      ? SupportedWallet.metamask
      : wallet;

  if (!useEthereum) {
    final provider = _findSolanaProvider(targetWallet);
    if (provider == null) {
      throw StateError('Instala ${targetWallet.label} en este navegador.');
    }
    final solana = SolanaProvider(provider);
    final account = await solana.connect().toDart;
    final key = account.getProperty<JSObject?>('publicKey'.toJS) ??
        provider.getProperty<JSObject?>('publicKey'.toJS);
    if (key == null) {
      throw StateError('No se pudo obtener la dirección de ${targetWallet.label}.');
    }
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

  final evmProvider = _findEvmProvider(targetWallet);
  if (evmProvider == null) {
    throw StateError('Instala ${targetWallet.label} en este navegador.');
  }
  final client = EthereumProvider(evmProvider);
  final accounts = await client
      .request({'method': 'eth_requestAccounts'}.jsify() as JSObject)
      .toDart as JSArray<JSString>;
  final address = accounts.toDart.first.toDart;
  await api.authenticate(address, (message) async {
    final hex = utf8
        .encode(message)
        .map((byte) => byte.toRadixString(16).padLeft(2, '0'))
        .join();
    final args = {
      'method': 'personal_sign',
      'params': ['0x$hex', address],
    }.jsify() as JSObject;
    return (await client.request(args).toDart as JSString).toDart;
  });
}
