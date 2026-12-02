import { BadRequestException } from '@nestjs/common';
import { Chart, MosaicBlock, PanelSpec } from './panel.dto';

export function fromCharts(charts: Chart[]): MosaicBlock[] {
  const blocks: MosaicBlock[] = [];
  for (let index = 0; index < charts.length;) {
    const remaining = charts.length - index;
    const size = remaining >= 4 ? 4 : remaining === 3 ? 3 : remaining === 2 ? 2 : 1;
    const mode =
      size === 4
        ? 'mosaic4'
        : size === 3
          ? 'bentoLeft3'
          : size === 2
            ? 'row2'
            : 'full1';
    blocks.push({
      id: 'block-' + index,
      mode,
      cells: charts.slice(index, index + size).map((chart, offset) => ({
        id: 'cell-' + (index + offset),
        span: size === 1 ? 2 : 1,
        split: 'none',
        chart,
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
    for (const cell of block.cells) {
      reserve(cell.id);
      if (!cell.chart || (cell.split !== 'none') !== Boolean(cell.miniChart))
        throw new BadRequestException('A split cell needs exactly two charts');
      charts.push(cell.chart);
      if (cell.miniChart) charts.push(cell.miniChart);
    }
    const count = block.cells.length;
    const validCount =
      (block.mode === 'full1' && count === 1) ||
      (['row2', 'asymLeft2', 'asymRight2'].includes(block.mode) && count === 2) ||
      (['row3', 'bentoLeft3', 'bentoRight3', 'heroTop3'].includes(block.mode) && count === 3) ||
      (['mosaic4', 'bento4'].includes(block.mode) && count === 4) ||
      (block.mode === 'mosaic4' && block.cells.reduce((acc, c) => acc + c.span, 0) === 4);
    if (!validCount) {
      throw new BadRequestException('Cell count does not match block geometry');
    }
  }
  if (charts.length > 12) throw new BadRequestException('Maximum 12 charts per dashboard');
  return { charts, blocks };
}
