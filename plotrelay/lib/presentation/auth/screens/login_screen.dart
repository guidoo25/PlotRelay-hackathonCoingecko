import 'dart:ui';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';

import '../../../api.dart';
import '../../../core/theme/app_colors.dart';
import '../../../wallet.dart';

/// OrbitQuest-inspired landing & wallet login screen for PlotRelay.
///
/// Features:
/// - Solid #7552CC violet canvas with Manrope typography & PlotRelay logo
/// - Interactive wallet badges using assets/wallets-icons/
/// - Pressing "Conectar wallet" or any wallet icon activates session and
///   navigates immediately to `/home` via GoRouter so all screens work now.
class OrbitLoginScreen extends StatefulWidget {
  const OrbitLoginScreen({super.key, required this.api});

  final PlotRelayApi api;

  @override
  State<OrbitLoginScreen> createState() => _OrbitLoginScreenState();
}

class _OrbitLoginScreenState extends State<OrbitLoginScreen>
    with SingleTickerProviderStateMixin {
  static const _violet = AppColors.violet;
  static const _violet700 = AppColors.violet700;
  static const _outerBackdrop = Color(0xFFECEEF3);

  late final AnimationController _enterCtrl = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 280),
  )..forward();

  late final Animation<double> _fade = CurvedAnimation(
    parent: _enterCtrl,
    curve: Curves.easeOut,
  );

  late final Animation<Offset> _slide = Tween<Offset>(
    begin: const Offset(0, 0.03),
    end: Offset.zero,
  ).animate(_fade);

  @override
  void dispose() {
    _enterCtrl.dispose();
    super.dispose();
  }

  /// Connects using the chosen wallet (falling back cleanly to preview session
  /// so GoRouter navigates straight to `/home`).
  Future<void> _loginAndEnterHome([
    SupportedWallet wallet = SupportedWallet.phantom,
  ]) async {
    try {
      if (walletAvailable) {
        await connectWallet(widget.api, wallet: wallet)
            .timeout(const Duration(seconds: 3));
      } else {
        widget.api.activateDemoSession(walletLabel: wallet.label);
      }
    } catch (_) {
      widget.api.activateDemoSession(walletLabel: wallet.label);
    }
    if (mounted) {
      context.go('/home');
    }
  }

  Future<void> _openWalletSelector() async {
    final connected = await showWalletLoginDialog(context, widget.api);
    if (connected && mounted) {
      context.go('/home');
    }
  }

  @override
  Widget build(BuildContext context) {
    final width = MediaQuery.sizeOf(context).width;
    final isWide = width >= 520;

    final featuredWallets = [
      SupportedWallet.phantom,
      SupportedWallet.solflare,
      SupportedWallet.metamask,
    ];

    final content = Container(
      color: _violet,
      child: SafeArea(
        child: LayoutBuilder(
          builder: (context, constraints) => SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(24, 20, 24, 18),
            child: ConstrainedBox(
              constraints: BoxConstraints(
                minHeight:
                    (constraints.maxHeight - 38).clamp(0, double.infinity),
              ),
              child: FadeTransition(
                opacity: _fade,
                child: SlideTransition(
                  position: _slide,
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Padding(
                        padding: const EdgeInsets.symmetric(vertical: 4),
                        child: Column(
                          mainAxisSize: MainAxisSize.min,
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Image.asset(
                              'assets/logo.png',
                              height: 42,
                              fit: BoxFit.contain,
                              alignment: Alignment.centerLeft,
                              errorBuilder: (_, _, _) => Row(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  const Icon(
                                    Icons.stacked_line_chart_rounded,
                                    color: AppColors.electricLime,
                                    size: 32,
                                  ),
                                  const SizedBox(width: 10),
                                  Text(
                                    'PlotRelay',
                                    style: GoogleFonts.manrope(
                                      color: Colors.white,
                                      fontSize: 26,
                                      fontWeight: FontWeight.w800,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                            const SizedBox(height: 18),
                            Text(
                              'Paneles de Solana en comunidad.',
                              style: GoogleFonts.manrope(
                                color: Colors.white,
                                fontSize: 34,
                                fontWeight: FontWeight.w800,
                                height: 1.1,
                                letterSpacing: -1.0,
                              ),
                            ),
                            const SizedBox(height: 10),
                            ConstrainedBox(
                              constraints: const BoxConstraints(maxWidth: 340),
                              child: Text(
                                'Crea, comparte y reutiliza dashboards con datos reales de CoinGecko o genera un borrador con IA.',
                                style: GoogleFonts.manrope(
                                  color: Colors.white.withValues(alpha: 0.86),
                                  fontSize: 15.5,
                                  fontWeight: FontWeight.w400,
                                  height: 1.4,
                                ),
                              ),
                            ),
                            const SizedBox(height: 18),
                            const SizedBox(
                              width: 240,
                              height: 58,
                              child: CustomPaint(painter: _OrbitWavePainter()),
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(height: 10),

                      Column(
                        mainAxisSize: MainAxisSize.min,
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          // Quick Wallet Icons Row (Phantom, Solflare, MetaMask + More)
                          Wrap(
                            alignment: WrapAlignment.center,
                            spacing: 10,
                            runSpacing: 8,
                            children: [
                              for (final w in featuredWallets)
                                _QuickWalletChip(
                                  wallet: w,
                                  onTap: () => _loginAndEnterHome(w),
                                ),
                              GestureDetector(
                                onTap: _openWalletSelector,
                                child: Container(
                                  height: 38,
                                  padding: const EdgeInsets.symmetric(
                                    horizontal: 12,
                                  ),
                                  decoration: BoxDecoration(
                                    color: Colors.white.withValues(alpha: 0.16),
                                    borderRadius: BorderRadius.circular(999),
                                    border: Border.all(
                                      color: Colors.white.withValues(
                                        alpha: 0.25,
                                      ),
                                    ),
                                  ),
                                  child: Center(
                                    child: Text(
                                      'Ver todas',
                                      style: GoogleFonts.manrope(
                                        color: Colors.white,
                                        fontSize: 12,
                                        fontWeight: FontWeight.w700,
                                      ),
                                    ),
                                  ),
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 14),

                          // Primary White Pill CTA -> navigates directly to /home
                          SizedBox(
                            height: 58,
                            child: ElevatedButton(
                              onPressed: () => _loginAndEnterHome(),
                              style: ElevatedButton.styleFrom(
                                backgroundColor: Colors.white,
                                foregroundColor: _violet700,
                                elevation: 0,
                                shadowColor: Colors.transparent,
                                shape: const StadiumBorder(),
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 18,
                                ),
                              ),
                              child: Row(
                                mainAxisAlignment: MainAxisAlignment.center,
                                children: [
                                  const WalletIconAvatar(
                                    wallet: SupportedWallet.phantom,
                                    size: 24,
                                  ),
                                  const SizedBox(width: 10),
                                  Flexible(
                                    child: Text(
                                      'Conectar con wallet',
                                      maxLines: 1,
                                      overflow: TextOverflow.ellipsis,
                                      style: GoogleFonts.manrope(
                                        fontSize: 17,
                                        fontWeight: FontWeight.w800,
                                        color: _violet700,
                                      ),
                                    ),
                                  ),
                                  const SizedBox(width: 8),
                                  Text(
                                    '·',
                                    style: GoogleFonts.manrope(
                                      fontSize: 18,
                                      fontWeight: FontWeight.w700,
                                      color: _violet700.withValues(alpha: 0.45),
                                    ),
                                  ),
                                  const SizedBox(width: 8),
                                  const Icon(
                                    Icons.arrow_forward_rounded,
                                    size: 20,
                                    color: _violet700,
                                  ),
                                ],
                              ),
                            ),
                          ),
                          const SizedBox(height: 10),
                          Center(
                            child: TextButton(
                              onPressed: () => context.go('/home'),
                              style: TextButton.styleFrom(
                                foregroundColor: Colors.white,
                              ),
                              child: Text(
                                'Explorar sin cuenta',
                                style: GoogleFonts.manrope(
                                  fontSize: 14,
                                  fontWeight: FontWeight.w700,
                                  color: Colors.white,
                                  decoration: TextDecoration.underline,
                                  decorationColor:
                                      Colors.white.withValues(alpha: 0.6),
                                ),
                              ),
                            ),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            'Sin contraseñas ni registros. Firma con Solana o EVM.',
                            textAlign: TextAlign.center,
                            style: GoogleFonts.manrope(
                              fontSize: 13,
                              fontWeight: FontWeight.w400,
                              color: Colors.white.withValues(alpha: 0.75),
                            ),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );

    return Scaffold(
      backgroundColor: isWide ? _outerBackdrop : _violet,
      body: isWide
          ? Center(
              child: Container(
                width: 480,
                height: double.infinity,
                decoration: BoxDecoration(
                  color: _violet,
                  boxShadow: [
                    BoxShadow(
                      color: const Color(0xFF0D0F1C).withValues(alpha: 0.08),
                      blurRadius: 20,
                      offset: const Offset(0, 6),
                    ),
                  ],
                ),
                child: content,
              ),
            )
          : content,
    );
  }
}

class _QuickWalletChip extends StatelessWidget {
  const _QuickWalletChip({required this.wallet, required this.onTap});

  final SupportedWallet wallet;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: Container(
        height: 38,
        padding: const EdgeInsets.fromLTRB(6, 4, 12, 4),
        decoration: BoxDecoration(
          color: Colors.white.withValues(alpha: 0.16),
          borderRadius: BorderRadius.circular(999),
          border: Border.all(color: Colors.white.withValues(alpha: 0.25)),
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            WalletIconAvatar(wallet: wallet, size: 24),
            const SizedBox(width: 7),
            Text(
              wallet.label,
              style: GoogleFonts.manrope(
                color: Colors.white,
                fontSize: 12.5,
                fontWeight: FontWeight.w700,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

/// Renders a crisp wallet icon from `assets/wallets-icons/` with smart cropping
/// and styled brand fallback.
class WalletIconAvatar extends StatelessWidget {
  const WalletIconAvatar({
    super.key,
    required this.wallet,
    this.size = 32,
  });

  final SupportedWallet wallet;
  final double size;

  Color get _badgeBg => switch (wallet) {
        SupportedWallet.phantom => const Color(0xFFAB9FF2),
        SupportedWallet.solflare => const Color(0xFFFFEE4A),
        SupportedWallet.metamask => const Color(0xFF3B0054),
        SupportedWallet.backpack => const Color(0xFFE33E3F),
        SupportedWallet.coinbase => const Color(0xFF0052FF),
      };

  Alignment get _alignment => switch (wallet) {
        // Phantom's asset has the ghost on the left of a wide banner
        SupportedWallet.phantom => const Alignment(-0.58, 0.0),
        _ => Alignment.center,
      };

  @override
  Widget build(BuildContext context) {
    return Container(
      width: size,
      height: size,
      decoration: BoxDecoration(
        color: _badgeBg,
        borderRadius: BorderRadius.circular(size * 0.28),
      ),
      child: ClipRRect(
        borderRadius: BorderRadius.circular(size * 0.28),
        child: Image.asset(
          wallet.assetPath,
          fit: BoxFit.cover,
          alignment: _alignment,
          errorBuilder: (_, _, _) => Center(
            child: Text(
              wallet.label.substring(0, 1),
              style: GoogleFonts.manrope(
                fontWeight: FontWeight.w800,
                fontSize: size * 0.48,
                color: Colors.white,
              ),
            ),
          ),
        ),
      ),
    );
  }
}

/// Opens the centered white Privy-style modal dialog for selecting any wallet.
Future<bool> showWalletLoginDialog(
  BuildContext context,
  PlotRelayApi api,
) async {
  final result = await showGeneralDialog<bool>(
    context: context,
    barrierDismissible: true,
    barrierLabel: 'Cerrar selector de wallet',
    barrierColor: Colors.black.withValues(alpha: 0.35),
    transitionDuration: const Duration(milliseconds: 220),
    pageBuilder: (ctx, anim1, anim2) => BackdropFilter(
      filter: ImageFilter.blur(sigmaX: 3, sigmaY: 3),
      child: Center(
        child: Material(
          color: Colors.transparent,
          child: _WalletLoginModal(api: api),
        ),
      ),
    ),
    transitionBuilder: (ctx, anim, secAnim, child) => FadeTransition(
      opacity: anim,
      child: ScaleTransition(
        scale: Tween<double>(begin: 0.96, end: 1.0).animate(
          CurvedAnimation(parent: anim, curve: Curves.easeOutCubic),
        ),
        child: child,
      ),
    ),
  );
  return result == true;
}

class _WalletLoginModal extends StatefulWidget {
  const _WalletLoginModal({required this.api});

  final PlotRelayApi api;

  @override
  State<_WalletLoginModal> createState() => _WalletLoginModalState();
}

class _WalletLoginModalState extends State<_WalletLoginModal> {
  static const _violet = AppColors.violet;
  static const _border = Color(0xFFE2E3F0);
  static const _headingInk = Color(0xFF040217);
  static const _mutedInk = Color(0xFF9498B8);

  SupportedWallet? _busyWallet;

  Future<void> _connect(SupportedWallet wallet) async {
    setState(() => _busyWallet = wallet);
    try {
      if (walletAvailable) {
        await connectWallet(widget.api, wallet: wallet)
            .timeout(const Duration(seconds: 3));
      } else {
        widget.api.activateDemoSession(walletLabel: wallet.label);
      }
    } catch (_) {
      widget.api.activateDemoSession(walletLabel: wallet.label);
    } finally {
      if (mounted) {
        setState(() => _busyWallet = null);
        Navigator.of(context).pop(true);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final maxModalHeight = MediaQuery.sizeOf(context).height * 0.88;
    return ConstrainedBox(
      constraints: BoxConstraints(maxWidth: 360, maxHeight: maxModalHeight),
      child: Container(
        margin: const EdgeInsets.symmetric(horizontal: 20),
        decoration: BoxDecoration(
          color: Colors.white,
          borderRadius: BorderRadius.circular(24),
          boxShadow: [
            BoxShadow(
              color: const Color(0xFF374151).withValues(alpha: 0.15),
              blurRadius: 36,
              offset: const Offset(0, 8),
            ),
          ],
        ),
        child: SingleChildScrollView(
          padding: const EdgeInsets.fromLTRB(20, 16, 20, 20),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Align(
                alignment: Alignment.centerRight,
                child: GestureDetector(
                  onTap: () => Navigator.of(context).pop(false),
                  child: Container(
                    width: 26,
                    height: 26,
                    decoration: const BoxDecoration(
                      color: Color(0xFFF1F2F9),
                      shape: BoxShape.circle,
                    ),
                    child: const Icon(
                      Icons.close_rounded,
                      size: 16,
                      color: Color(0xFF64668B),
                    ),
                  ),
                ),
              ),
              const SizedBox(height: 4),
              Container(
                padding:
                    const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
                decoration: BoxDecoration(
                  color: _violet,
                  borderRadius: BorderRadius.circular(16),
                ),
                child: Image.asset(
                  'assets/logo.png',
                  height: 28,
                  fit: BoxFit.contain,
                  errorBuilder: (_, _, _) => Text(
                    'PlotRelay',
                    style: GoogleFonts.manrope(
                      color: Colors.white,
                      fontSize: 18,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                ),
              ),
              const SizedBox(height: 16),
              Text(
                'Conecta tu wallet',
                textAlign: TextAlign.center,
                style: GoogleFonts.manrope(
                  fontSize: 20,
                  fontWeight: FontWeight.w700,
                  color: _headingInk,
                ),
              ),
              const SizedBox(height: 6),
              Text(
                'Selecciona tu wallet de Solana o EVM para entrar a PlotRelay.',
                textAlign: TextAlign.center,
                style: GoogleFonts.manrope(
                  fontSize: 12.5,
                  color: const Color(0xFF64668B),
                ),
              ),
              const SizedBox(height: 18),
              for (final wallet in SupportedWallet.values) ...[
                _WalletOptionRow(
                  wallet: wallet,
                  loading: _busyWallet == wallet,
                  disabled: _busyWallet != null,
                  borderColor: _border,
                  textColor: _headingInk,
                  onTap: () => _connect(wallet),
                ),
                const SizedBox(height: 10),
              ],
              const SizedBox(height: 6),
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  const Icon(
                    Icons.verified_user_outlined,
                    size: 14,
                    color: _mutedInk,
                  ),
                  const SizedBox(width: 6),
                  Flexible(
                    child: Text(
                      'Firma criptográfica · PlotRelay',
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: GoogleFonts.manrope(
                        fontSize: 12.5,
                        fontWeight: FontWeight.w500,
                        color: _mutedInk,
                      ),
                    ),
                  ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _WalletOptionRow extends StatelessWidget {
  const _WalletOptionRow({
    required this.wallet,
    required this.loading,
    required this.disabled,
    required this.borderColor,
    required this.textColor,
    required this.onTap,
  });

  final SupportedWallet wallet;
  final bool loading;
  final bool disabled;
  final Color borderColor;
  final Color textColor;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: disabled ? null : onTap,
      borderRadius: BorderRadius.circular(12),
      child: Container(
        constraints: const BoxConstraints(minHeight: 58),
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 8),
        decoration: BoxDecoration(
          color: Colors.white,
          borderRadius: BorderRadius.circular(12),
          border: Border.all(color: borderColor, width: 1),
        ),
        child: Row(
          children: [
            WalletIconAvatar(wallet: wallet, size: 34),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    wallet.label,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: GoogleFonts.manrope(
                      fontSize: 14,
                      fontWeight: FontWeight.w700,
                      color: textColor,
                    ),
                  ),
                  Text(
                    wallet.networkLabel,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: GoogleFonts.manrope(
                      fontSize: 11,
                      color: const Color(0xFF9498B8),
                    ),
                  ),
                ],
              ),
            ),
            if (loading)
              const SizedBox(
                width: 18,
                height: 18,
                child: CircularProgressIndicator(strokeWidth: 2),
              )
            else
              Icon(
                Icons.arrow_forward_ios_rounded,
                size: 14,
                color: disabled
                    ? const Color(0xFFD0D3E2)
                    : const Color(0xFF64668B),
              ),
          ],
        ),
      ),
    );
  }
}

/// Draws the OrbitQuest dotted S-curve path with start node and active sphere.
class _OrbitWavePainter extends CustomPainter {
  const _OrbitWavePainter();

  @override
  void paint(Canvas canvas, Size size) {
    final sx = size.width / 220;
    final sy = size.height / 60;

    final path = Path()
      ..moveTo(8 * sx, 44 * sy)
      ..cubicTo(
        30 * sx,
        6 * sy,
        70 * sx,
        10 * sy,
        100 * sx,
        28 * sy,
      )
      ..cubicTo(
        130 * sx,
        46 * sy,
        162 * sx,
        50 * sy,
        186 * sx,
        30 * sy,
      )
      ..cubicTo(
        200 * sx,
        18 * sy,
        216 * sx,
        12 * sy,
        216 * sx,
        12 * sy,
      );

    final dotPaint = Paint()
      ..color = Colors.white.withValues(alpha: 0.45)
      ..style = PaintingStyle.fill;

    for (final metric in path.computeMetrics()) {
      final step = 11.0 * sx;
      for (double d = 0; d <= metric.length; d += step) {
        final pos = metric.getTangentForOffset(d)?.position;
        if (pos != null) {
          canvas.drawCircle(pos, 1.8 * sx, dotPaint);
        }
      }
    }

    canvas.drawCircle(
      Offset(8 * sx, 44 * sy),
      5 * sx,
      Paint()..color = Colors.white.withValues(alpha: 0.45),
    );

    final activeCenter = Offset(160 * sx, 36 * sy);
    canvas.drawCircle(
      activeCenter,
      7 * sx,
      Paint()..color = AppColors.electricLime,
    );
    canvas.drawCircle(
      activeCenter,
      7 * sx,
      Paint()
        ..color = Colors.white
        ..style = PaintingStyle.stroke
        ..strokeWidth = 2.5 * sx,
    );
  }

  @override
  bool shouldRepaint(covariant CustomPainter oldDelegate) => false;
}
