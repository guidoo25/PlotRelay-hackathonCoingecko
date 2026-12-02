import 'package:flutter/material.dart';
import '../../../api.dart';

const lineTextures = {
  'plain': 'Lisa',
  'leaf': 'Hojas',
  'crystal': 'Cristal',
  'pearl': 'Perlas',
  'stitch': 'Puntadas',
};
const linePalettes = {
  'Bosque': ['#BCEB83', '#408756'],
  'Otoño': ['#F0C477', '#AE6342'],
  'Lava': ['#FFD166', '#F16B38'],
  'Hielo': ['#ACECFF', '#658ECA'],
  'Orquídea': ['#DEAEFF', '#8965CC'],
  'Coral': ['#FFB6A3', '#F37689'],
};

class LineMaterialEditor extends StatelessWidget {
  const LineMaterialEditor({
    super.key,
    required this.chart,
    required this.onChange,
  });
  final Json chart;
  final ValueChanged<Json>? onChange;

  @override
  Widget build(BuildContext context) {
    final selectedPalette = linePalettes.entries
        .where(
          (entry) => entry.value.join() == (chart['colors'] as List?)?.join(),
        )
        .firstOrNull;
    return Wrap(
      spacing: 12,
      children: [
        DropdownButton<String>(
          value: chart['texture'] as String? ?? 'plain',
          items: [
            for (final entry in lineTextures.entries)
              DropdownMenuItem(value: entry.key, child: Text(entry.value)),
          ],
          onChanged: onChange == null
              ? null
              : (value) => onChange!({'texture': value}),
        ),
        DropdownButton<String>(
          hint: const Text('Paleta'),
          value: selectedPalette?.key,
          items: [
            for (final name in linePalettes.keys)
              DropdownMenuItem(value: name, child: Text(name)),
          ],
          onChanged: onChange == null
              ? null
              : (value) => onChange!({'colors': linePalettes[value]}),
        ),
        DropdownButton<double>(
          hint: const Text('Grosor'),
          value: [2.0, 4.0, 6.0, 8.0].contains(chart['lineWidth'])
              ? (chart['lineWidth'] as num).toDouble()
              : null,
          items: [
            for (final width in [2.0, 4.0, 6.0, 8.0])
              DropdownMenuItem(
                value: width,
                child: Text('${width.toInt()} px'),
              ),
          ],
          onChanged: onChange == null
              ? null
              : (value) => onChange!({'lineWidth': value}),
        ),
      ],
    );
  }
}

void paintLineMaterial(
  Canvas canvas,
  Path path,
  List<Color> colors,
  String texture,
  double width,
) {
  canvas.drawPath(
    path,
    Paint()
      ..color = colors.first
      ..style = PaintingStyle.stroke
      ..strokeJoin = StrokeJoin.round
      ..strokeWidth = width,
  );
  if (texture == 'plain') return;
  final radius = width + 2;
  final leaf = Path()
    ..moveTo(0, 0)
    ..quadraticBezierTo(radius * .1, -radius, radius * 1.6, -radius)
    ..quadraticBezierTo(radius * 1.3, 0, 0, 0)
    ..close();
  final crystal = Path()
    ..moveTo(-radius, 0)
    ..lineTo(0, -radius * .75)
    ..lineTo(radius, 0)
    ..lineTo(0, radius * .75)
    ..close();
  final paint = Paint();
  for (final metric in path.computeMetrics()) {
    var index = 0;
    for (
      double distance = radius;
      distance < metric.length;
      distance += radius * 2.7
    ) {
      final tangent = metric.getTangentForOffset(distance);
      if (tangent == null) continue;
      canvas.save();
      canvas.translate(tangent.position.dx, tangent.position.dy);
      canvas.rotate(tangent.angle);
      if (index.isOdd) canvas.scale(1, -1);
      paint.color = colors[index % colors.length];
      switch (texture) {
        case 'leaf':
          canvas.drawPath(leaf, paint);
          canvas.drawLine(
            Offset.zero,
            Offset(radius * 1.2, -radius * .7),
            Paint()
              ..color = Colors.black38
              ..strokeWidth = .8,
          );
        case 'crystal':
          canvas.drawPath(crystal, paint);
        case 'pearl':
          canvas.drawCircle(Offset.zero, radius * .7, paint);
          canvas.drawCircle(
            Offset(-radius * .2, -radius * .2),
            radius * .17,
            Paint()..color = Colors.white70,
          );
        case 'stitch':
          canvas.drawLine(
            Offset(-radius * .4, radius * .6),
            Offset(radius * .4, -radius * .6),
            paint..strokeWidth = width,
          );
      }
      canvas.restore();
      index++;
    }
  }
}
