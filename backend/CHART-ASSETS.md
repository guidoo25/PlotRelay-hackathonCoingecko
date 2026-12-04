# Chart materials and stickers

`GET /api/stickers` and `GET /api/textures` expose the catalog with Spanish and English labels, source credits and original PNG URLs. All catalog files and PNGs are bundled in the Android app for offline use. Re-import originals with `python3 scripts/import-chart-assets.py` from the repository root.

Stickers are selected randomly from the bullish, bearish or neutral category according to the displayed series movement. The native app uses the first and last displayed values, with a ±0.5% neutral band. These are reactions to historical movement, not predictions. The selection remains fixed during animation and does not involve the chat composer or an LLM. Explicit manually placed stickers override automatic selection; an empty sticker array hides automatic stickers.

Manual stickers support `anchor: free | high | low | latest` and `scale: 0.5..3`, retaining normalized `x` and `y` for free placement. Anchor positions use the data being plotted, including bar heights.

`GET /api/chart-effects` lists `fire`, `radioactive` and `electric`. Set a chart's `effects` to an array of up to three `{kind, anchor}` entries; effect anchors are `high`, `low` or `latest`. Effects run from cached data at 20 fps on visible native charts and respect disabled system animations. Android home widgets render a static representative frame.

Textures keep their original colors instead of being darkened by a multiply tint. Tile textures fill areas and bars; a colored edge keeps the series legible. Texture bitmaps are loaded once per prepared renderer, not once per frame.

## Sources

- Additional emoji PNGs: [Twemoji](https://github.com/twitter/twemoji), Twitter/Twemoji contributors, [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Original files are unchanged.
- Additional tiling materials: [Subtle Patterns](https://github.com/atlemo/SubtlePatterns), distributed by Toptal, [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/). Original pattern filenames are recorded in each entry's source and credit. Original files are unchanged.
- Biden PNG: [V11012 on Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Joe_Biden_Official_portrait_2021_2.png), [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Original file is unchanged.
- Existing photos, memes and logos retain their per-entry sources and credits in `stickers/catalog.json`.

The chat currently uses local panel composition rules. Connecting an actual language model remains separate work. The model should compose metrics and pools from crypto context; sticker randomness stays in the renderer/catalog layer.
