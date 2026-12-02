export const presets = [
  { id: 'lava-v1', colors: ['#FFD166', '#FF7518', '#BA2449'], fill: 'underLine', texture: 'grain', motion: 'down', cycleSeconds: 8 },
  { id: 'static-v1', colors: ['#907AFF', '#292055'], fill: 'underLine', texture: 'none', motion: 'none', cycleSeconds: 0 },
];
export const stickers = [{ id: 'flame-v1', glyph: '🔥' }, { id: 'orbit-v1', glyph: '🪐' }];
export const mosaicTemplates = [
  {
    id: 'mosaic-4',
    name: 'Mosaico 4',
    description: 'Cuadrícula 2×2 draggable dividida por bloques y sub-celdas 50%.',
    blocks: [
      { id: 'b1', mode: 'mosaic4', columns: 2 },
    ],
  },
  {
    id: 'split-2x2',
    name: 'Dos bloques (2 + 2)',
    description: 'Dos bloques horizontales independientes de 2 cuadrículas cada uno.',
    blocks: [
      { id: 'b1', mode: 'row2', columns: 2 },
      { id: 'b2', mode: 'row2', columns: 2 },
    ],
  },
  {
    id: 'hero-1-plus-2',
    name: '1 ancho (2 col) + 2 (50%)',
    description: 'Un bloque principal de 2 columnas arriba y dos celdas al 50% abajo.',
    blocks: [
      { id: 'b1', mode: 'full1', columns: 1 },
      { id: 'b2', mode: 'row2', columns: 2 },
    ],
  },
];
