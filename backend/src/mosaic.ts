import { BadRequestException } from '@nestjs/common';
import { Chart, MosaicBlock, PanelSpec } from './panel.dto';

export function fromCharts(charts: Chart[]): MosaicBlock[] {
  const blocks: MosaicBlock[] = [];
  for (let index = 0; index < charts.length;) {
    const remaining = charts.length - index;
    const size = remaining >= 4 ? 4 : remaining >= 2 ? 2 : 1;
    blocks.push({
      id: 'block-' + index,
      mode: size === 4 ? 'mosaic4' : size === 2 ? 'row2' : 'full1',
      cells: charts.slice(index, index + size).map((chart, offset) => ({
        id: 'cell-' + (index + offset), span: size === 1 ? 2 : 1, split: 'none', chart,
      })),
    });
    index += size;
  }
  return blocks;
}

export function mosaicSpec(blocks: MosaicBlock[]): PanelSpec {
  const charts: Chart[] = [];
  const ids = new Set<string>();
  function reserve(id: string) {
    if (!id.trim() || ids.has(id)) throw new BadRequestException('Each mosaic element needs a unique id');
    ids.add(id);
  }
  for (const block of blocks) {
    reserve(block.id);
    let used = 0;
    for (const cell of block.cells) {
      reserve(cell.id);
      if (cell.span === 2 && used % 2) throw new BadRequestException('A full-width cell must start a row');
      used += cell.span;
      if (!cell.chart || (cell.split !== 'none') !== Boolean(cell.miniChart))
        throw new BadRequestException('A split cell needs exactly two charts');
      charts.push(cell.chart);
      if (cell.miniChart) charts.push(cell.miniChart);
    }
    const capacity = block.mode === 'mosaic4' ? 4 : 2;
    if (used !== capacity || (block.mode === 'full1' && block.cells.length !== 1) ||
        (block.mode === 'row2' && block.cells.length !== 2))
      throw new BadRequestException('Cell spans do not match block geometry');
  }
  if (charts.length > 12) throw new BadRequestException('Maximum 12 charts per dashboard');
  return { charts, blocks };
}
