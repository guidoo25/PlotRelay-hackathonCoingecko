import 'dart:ui';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';

import '../../../api.dart';
import '../../../core/widgets/author_avatar.dart';
import '../../../wallet.dart';

/// OrbitQuest-inspired landing & wallet login screen for PlotRelay.
///
/// Matches the visual hierarchy, palette (#7552CC violet, #037EF3 accent sphere,
/// #523599 CTA ink, Manrope typography, dotted trajectory graphic, and
/// centered white modal sheet) of https://orbitquestapp.onrender.com/.
class OrbitLoginScreen extends StatefulWidget {
  const OrbitLoginScreen({super.key, required this.api});

  final PlotRelayApi api;

  @override
  State<OrbitLoginScreen> createState() => _OrbitLoginScreenState();
}

class _OrbitLoginScreenState extends State<OrbitLoginScreen>
    with SingleTickerProviderStateMixin {
  static const _violet = Color(0xFF7552CC);
  static const _violet700 = Color(0xFF523599);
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

  Future<void> _openWalletModal() async {
    final connected = await showWalletLoginDialog(context, widget.api);
    if (connected && mounted) {
      context.go('/home');
    }
  }

  @override
  Widget build(BuildContext context) {
    final width = MediaQuery.sizeOf(context).width;
    final isWide = width >= 520;

    final content = Container(
      color: _violet,
      child: SafeArea(
        child: LayoutBuilder(
          builder: (context, constraints) => SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(24, 32, 24, 24),
            child: ConstrainedBox(
              constraints: BoxConstraints(
                minHeight: (constraints.maxHeight - 56).clamp(
                  0,
                  double.infinity,
                ),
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
                        padding: const EdgeInsets.symmetric(vertical: 12),
                        child: Column(
                          mainAxisSize: MainAxisSize.min,
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            // User-provided PlotRelay logo (white wordmark + lime icon)
                            Image.asset(
                              'assets/logo.png',
                              height: 48,
                              fit: BoxFit.contain,
                              alignment: Alignment.centerLeft,
                              errorBuilder: (_, _, _) => Row(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  const Icon(
                                    Icons.stacked_line_chart_rounded,
                                    color: Color(0xFFB8FF8D),
                                    size: 34,
                                  ),
                                  const SizedBox(width: 10),
                                  Text(
                                    'PlotRelay',
                                    style: GoogleFonts.manrope(
                                      color: Colors.white,
                                      fontSize: 28,
                                      fontWeight: FontWeight.w800,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                            const SizedBox(height: 24),
                            Text(
                              'Tu radar de pools en Solana.',
                              style: GoogleFonts.manrope(
                                color: Colors.white,
                                fontSize: 38,
                                fontWeight: FontWeight.w800,
                                height: 1.1,
                                letterSpacing: -1.1,
                              ),
                            ),
                            const SizedBox(height: 12),
                            ConstrainedBox(
                              constraints: const BoxConstraints(maxWidth: 330),
                              child: Text(
                                'Paneles on-chain, gráficos en vivo y remixes de la comunidad.',
                                style: GoogleFonts.manrope(
                                  color: Colors.white.withValues(alpha: 0.85),
                                  fontSize: 17.5,
                                  fontWeight: FontWeight.w400,
                                  height: 1.45,
                                ),
                              ),
                            ),
                            const SizedBox(height: 28),
                            const SizedBox(
                              width: 260,
                              height: 71,
                              child: CustomPaint(painter: _OrbitWavePainter()),
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(height: 16),
                      Column(
                        mainAxisSize: MainAxisSize.min,
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          // Bottom White Pill CTA
                          SizedBox(
                            height: 58,
                            child: ElevatedButton(
                              onPressed: _openWalletModal,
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
                                  const Icon(
                                    Icons.account_balance_wallet_outlined,
                                    size: 22,
                                    color: _violet700,
                                  ),
                                  const SizedBox(width: 8),
                                  Flexible(
                                    child: Text(
                                      'Conectar wallet',
                                      maxLines: 1,
                                      overflow: TextOverflow.ellipsis,
                                      style: GoogleFonts.manrope(
                                        fontSize: 17,
                                        fontWeight: FontWeight.w700,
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
                                      color: _violet700.withValues(alpha: 0.5),
                                    ),
                                  ),
                                  const SizedBox(width: 8),
                                  const Icon(
                                    Icons.bolt_rounded,
                                    size: 22,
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
                                  fontSize: 14.5,
                                  fontWeight: FontWeight.w700,
                                  color: Colors.white,
                                  decoration: TextDecoration.underline,
                                  decorationColor: Colors.white.withValues(
                                    alpha: 0.6,
                                  ),
                                ),
                              ),
                            ),
                          ),
                          const SizedBox(height: 4),
                          Text(
                            'Sin contraseñas ni instalaciones. Firma con tu wallet.',
                            textAlign: TextAlign.center,
                            style: GoogleFonts.manrope(
                              fontSize: 13.5,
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

/// Opens the centered white Privy-style modal dialog for selecting a wallet.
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
        scale: Tween<double>(
          begin: 0.96,
          end: 1.0,
        ).animate(CurvedAnimation(parent: anim, curve: Curves.easeOutCubic)),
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
  static const _violet = Color(0xFF7552CC);
  static const _border = Color(0xFFE2E3F0);
  static const _headingInk = Color(0xFF040217);
  static const _mutedInk = Color(0xFF9498B8);

  SupportedWallet? _busyWallet;

  Future<void> _connect(SupportedWallet wallet) async {
    setState(() => _busyWallet = wallet);
    try {
      await connectWallet(widget.api, wallet: wallet);
      if (mounted) Navigator.of(context).pop(true);
    } catch (error) {
      if (mounted) showErrorSnack(context, error);
    } finally {
      if (mounted) setState(() => _busyWallet = null);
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
              // Top-right close button (24x24 circle #F1F2F9)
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

              // Brand badge holding white/lime logo.png cleanly
              Container(
                padding: const EdgeInsets.symmetric(
                  horizontal: 16,
                  vertical: 10,
                ),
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
                  fontWeight: FontWeight.w600,
                  color: _headingInk,
                ),
              ),
              const SizedBox(height: 6),
              Text(
                walletAvailable
                    ? 'Elige una wallet de Solana o EVM para firmar tu sesión.'
                    : 'La firma directa de wallets está disponible en PlotRelay Web.',
                textAlign: TextAlign.center,
                style: GoogleFonts.manrope(
                  fontSize: 12.5,
                  color: const Color(0xFF64668B),
                ),
              ),
              const SizedBox(height: 18),

              // Supported wallets list
              for (final wallet in SupportedWallet.values) ...[
                _WalletOptionRow(
                  wallet: wallet,
                  loading: _busyWallet == wallet,
                  disabled: _busyWallet != null || !walletAvailable,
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

  Color get _badgeBg => switch (wallet) {
    SupportedWallet.phantom => const Color(0xFFAB9FF2).withValues(alpha: 0.22),
    SupportedWallet.solflare => const Color(0xFFFC7227).withValues(alpha: 0.16),
    SupportedWallet.backpack => const Color(0xFFE33E3F).withValues(alpha: 0.16),
    SupportedWallet.metamask => const Color(0xFFF6851B).withValues(alpha: 0.18),
    SupportedWallet.coinbase => const Color(0xFF0052FF).withValues(alpha: 0.14),
  };

  Color get _badgeInk => switch (wallet) {
    SupportedWallet.phantom => const Color(0xFF523599),
    SupportedWallet.solflare => const Color(0xFFD9531E),
    SupportedWallet.backpack => const Color(0xFFC92A2A),
    SupportedWallet.metamask => const Color(0xFFCC6208),
    SupportedWallet.coinbase => const Color(0xFF0052FF),
  };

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
            Container(
              width: 32,
              height: 32,
              decoration: BoxDecoration(
                color: _badgeBg,
                borderRadius: BorderRadius.circular(8),
              ),
              child: ClipRRect(
                borderRadius: BorderRadius.circular(8),
                child: Image.asset(
                  'assets/${wallet.id}.png',
                  fit: BoxFit.contain,
                  errorBuilder: (_, _, _) => Center(
                    child: Text(
                      wallet.label.substring(0, 1),
                      style: GoogleFonts.manrope(
                        fontWeight: FontWeight.w800,
                        fontSize: 15,
                        color: _badgeInk,
                      ),
                    ),
                  ),
                ),
              ),
            ),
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
                      fontWeight: FontWeight.w600,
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

/// Draws the OrbitQuest dotted S-curve path with start node and active blue sphere.
class _OrbitWavePainter extends CustomPainter {
  const _OrbitWavePainter();

  @override
  void paint(Canvas canvas, Size size) {
    final sx = size.width / 220;
    final sy = size.height / 60;

    final path = Path()
      ..moveTo(8 * sx, 44 * sy)
      ..cubicTo(30 * sx, 6 * sy, 70 * sx, 10 * sy, 100 * sx, 28 * sy)
      ..cubicTo(130 * sx, 46 * sy, 162 * sx, 50 * sy, 186 * sx, 30 * sy)
      ..cubicTo(200 * sx, 18 * sy, 216 * sx, 12 * sy, 216 * sx, 12 * sy);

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

    // Starting dot
    canvas.drawCircle(
      Offset(8 * sx, 44 * sy),
      5 * sx,
      Paint()..color = Colors.white.withValues(alpha: 0.45),
    );

    // Active waypoint sphere (#037EF3 with #FFFFFF stroke)
    final activeCenter = Offset(160 * sx, 36 * sy);
    canvas.drawCircle(
      activeCenter,
      7 * sx,
      Paint()..color = const Color(0xFF037EF3),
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
