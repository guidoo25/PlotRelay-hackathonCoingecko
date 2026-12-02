export const presets = [
  { id: 'lava-v1', colors: ['#FFD166', '#FF7518', '#BA2449'], fill: 'underLine', texture: 'grain', motion: 'down', cycleSeconds: 8 },
  { id: 'static-v1', colors: ['#907AFF', '#292055'], fill: 'underLine', texture: 'none', motion: 'none', cycleSeconds: 0 },
];
export const stickers = [{ id: 'flame-v1', glyph: '🔥' }, { id: 'orbit-v1', glyph: '🪐' }];
export const mosaicTemplates = [
  {
    id: 'mosaic-4',
    name: 'Mosaico 2×2',
    description: 'Cuatro gráficas en cuadrícula 2×2 draggable.',
    blocks: [{ id: 'b1', mode: 'mosaic4', columns: 2 }],
  },
  {
    id: 'bento-4',
    name: 'Hero + 3 columnas',
    description: 'Una gráfica principal al 100% arriba y 3 gráficas abajo.',
    blocks: [{ id: 'b1', mode: 'bento4', columns: 3 }],
  },
  {
    id: 'bento-left-3',
    name: 'Bento 3 (Hero izquierda)',
    description: 'Una gráfica alta a la izquierda y dos apiladas a la derecha.',
    blocks: [{ id: 'b1', mode: 'bentoLeft3', columns: 2 }],
  },
  {
    id: 'bento-right-3',
    name: 'Bento 3 (Hero derecha)',
    description: 'Dos gráficas apiladas a la izquierda y una alta a la derecha.',
    blocks: [{ id: 'b1', mode: 'bentoRight3', columns: 2 }],
  },
  {
    id: 'row-3',
    name: '3 columnas',
    description: 'Tres gráficas en fila (33% cada una).',
    blocks: [{ id: 'b1', mode: 'row3', columns: 3 }],
  },
  {
    id: 'asym-left-2',
    name: 'Asimétrico 66 / 34',
    description: 'Dos gráficas con proporción 2:1.',
    blocks: [{ id: 'b1', mode: 'asymLeft2', columns: 3 }],
  },
];
