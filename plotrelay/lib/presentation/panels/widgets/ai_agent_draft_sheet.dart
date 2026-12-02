import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';

import '../../../api.dart';
import '../../../core/theme/app_colors.dart';

/// Generates an editable Solana dashboard draft from a natural-language prompt
/// so the user can jump straight into [PanelEditorScreen] and tweak/publish it.
Future<Json?> showAgentDraftSheet(BuildContext context) {
  return showModalBottomSheet<Json>(
    context: context,
    isScrollControlled: true,
    backgroundColor: Colors.transparent,
    builder: (_) => const _AgentDraftSheet(),
  );
}

class _AgentDraftSheet extends StatefulWidget {
  const _AgentDraftSheet();

  @override
  State<_AgentDraftSheet> createState() => _AgentDraftSheetState();
}

class _AgentDraftSheetState extends State<_AgentDraftSheet> {
  final TextEditingController _promptCtrl = TextEditingController();

  static const _suggestions = [
    'Precio y liquidez de SOL y BONK con estilo Lava',
    'Volumen 24h de JUP vs SOL en Orca y Raydium',
    'Radar de memecoins: BONK + WIF en tiempo real',
  ];

  @override
  void dispose() {
    _promptCtrl.dispose();
    super.dispose();
  }

  Json _generateDraftFromPrompt(String raw) {
    final text = raw.trim();
    final lower = text.toLowerCase();

    final wantsVolume =
        lower.contains('volumen') || lower.contains('24h') || lower.contains('volume');
    final wantsLiquidity =
        lower.contains('liquidez') || lower.contains('pool') || lower.contains('tvl');
    final isIndigo = lower.contains('índigo') ||
        lower.contains('indigo') ||
        lower.contains('morado') ||
        lower.contains('violet');

    final preset = isIndigo ? 'static-v1' : 'lava-v1';
    final charts = <Json>[];

    if (lower.contains('bonk')) {
      charts.add({
        'pool': 'HVNwzt7Pxfu76KHCMQPTLuTCLTm6WnQ1esLv4eizseSv',
        'metric': 'base_token_price_usd',
        'preset': preset,
        'stickers': [
          {'assetId': 'flame-v1', 'x': 0.8, 'y': 0.25},
        ],
      });
    }
    if (lower.contains('jup')) {
      charts.add({
        'pool': 'EYj9xKw6ZszwpyNibHY7JD5o3QgTVrSdcBp1fMJhrR9o',
        'metric': wantsVolume ? 'volume_usd.h24' : 'base_token_price_usd',
        'preset': preset,
      });
    }
    if (lower.contains('wif')) {
      charts.add({
        'pool': 'EP2ib6dYdEeqD8MfE2ezHCxX3kP3K2eLKkirfPm5eyMx',
        'metric': 'base_token_price_usd',
        'preset': 'static-v1',
      });
    }
    if (charts.isEmpty || lower.contains('sol')) {
      charts.insert(0, {
        'pool': '58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2',
        'metric': 'base_token_price_usd',
        'preset': preset,
      });
    }
    if (wantsLiquidity && charts.length < 4) {
      charts.add({
        'pool': charts.first['pool'],
        'metric': 'reserve_in_usd',
        'preset': 'static-v1',
      });
    } else if (wantsVolume &&
        !charts.any((c) => c['metric'] == 'volume_usd.h24')) {
      charts.add({
        'pool': charts.first['pool'],
        'metric': 'volume_usd.h24',
        'preset': preset,
      });
    }

    return {
      'title': text.isEmpty ? 'Radar Solana · Borrador IA' : text,
      'spec': {'charts': charts},
    };
  }

  @override
  Widget build(BuildContext context) {
    final bottomInset = MediaQuery.of(context).viewInsets.bottom;

    return Container(
      padding: EdgeInsets.fromLTRB(20, 14, 20, 24 + bottomInset),
      decoration: const BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.vertical(top: Radius.circular(28)),
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Center(
            child: Container(
              width: 38,
              height: 4,
              decoration: BoxDecoration(
                color: Colors.grey.shade300,
                borderRadius: BorderRadius.circular(2),
              ),
            ),
          ),
          const SizedBox(height: 16),
          Row(
            children: [
              Container(
                width: 44,
                height: 44,
                decoration: BoxDecoration(
                  color: AppColors.violetSoft,
                  borderRadius: BorderRadius.circular(14),
                ),
                child: ClipRRect(
                  borderRadius: BorderRadius.circular(14),
                  child: Image.asset(
                    'assets/relay-paper.webp',
                    fit: BoxFit.cover,
                    errorBuilder: (_, _, _) => const Icon(
                      Icons.auto_awesome_rounded,
                      color: AppColors.violet,
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'Agente PlotRelay',
                      style: GoogleFonts.manrope(
                        fontSize: 18,
                        fontWeight: FontWeight.w800,
                        color: AppColors.ink,
                      ),
                    ),
                    Text(
                      'Describe el panel y genera un borrador editable con CoinGecko.',
                      style: GoogleFonts.manrope(
                        fontSize: 12.5,
                        color: AppColors.lightTextSecondary,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 16),
          TextField(
            controller: _promptCtrl,
            maxLines: 2,
            decoration: InputDecoration(
              hintText:
                  'Ej: Compara precio y liquidez de SOL y BONK con estilo Lava...',
              filled: true,
              fillColor: AppColors.lightSurfaceVariant,
              border: OutlineInputBorder(
                borderRadius: BorderRadius.circular(16),
                borderSide: BorderSide.none,
              ),
            ),
          ),
          const SizedBox(height: 12),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              for (final suggestion in _suggestions)
                ActionChip(
                  backgroundColor: AppColors.violetSoft,
                  side: BorderSide.none,
                  label: Text(
                    suggestion,
                    style: GoogleFonts.manrope(
                      fontSize: 11.5,
                      fontWeight: FontWeight.w600,
                      color: AppColors.violet700,
                    ),
                  ),
                  onPressed: () {
                    _promptCtrl.text = suggestion;
                  },
                ),
            ],
          ),
          const SizedBox(height: 18),
          SizedBox(
            height: 52,
            child: FilledButton.icon(
              onPressed: () {
                final draft = _generateDraftFromPrompt(_promptCtrl.text);
                Navigator.of(context).pop(draft);
              },
              style: FilledButton.styleFrom(
                backgroundColor: AppColors.violet,
                foregroundColor: Colors.white,
                shape: const StadiumBorder(),
              ),
              icon: const Icon(Icons.auto_awesome_rounded, size: 18),
              label: Text(
                'Generar borrador editable',
                style: GoogleFonts.manrope(
                  fontWeight: FontWeight.w700,
                  fontSize: 15,
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }
}
