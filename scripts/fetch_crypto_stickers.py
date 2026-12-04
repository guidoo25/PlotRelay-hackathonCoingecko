"""Populate PlotRelay's sticker catalog from curated public image sources.

Run with Python 3 and ImageMagick 7. The cache can be reused offline.
"""

import argparse
import hashlib
import json
import shutil
import subprocess
import tempfile
import zipfile
from pathlib import Path
from urllib.parse import quote


ROOT = Path(__file__).resolve().parents[1]
STICKERS = ROOT / "backend" / "stickers"
COINGECKO_KIT = (
    "https://3936590801-files.gitbook.io/~/files/v0/b/gitbook-x-prod.appspot.com/o/"
    "spaces%2FuBDUa2ODcAkHHV15nEGc%2Fuploads%2FwxPh8w7T5qZabdC5qb0i%2F"
    "CG-GT%20Logos.zip?alt=media&token=57828ee9-0a87-4598-92a1-7a580f0f861b"
)
MEME_API = "https://api.imgflip.com/get_memes"


def download(url, cache, filename):
    destination = cache / filename
    if not destination.exists():
        partial = destination.with_suffix(".download")
        try:
            subprocess.run(
                ["curl", "-fsSL", "--max-time", "30", "--max-filesize", "25000000",
                 "--user-agent", "PlotRelayStickerImporter/1.0", "-o", str(partial), url],
                check=True,
            )
            partial.replace(destination)
        finally:
            partial.unlink(missing_ok=True)
    return destination


def commons(filename):
    name = filename.replace(" ", "_")
    digest = hashlib.md5(name.encode(), usedforsecurity=False).hexdigest()
    return (
        f"https://upload.wikimedia.org/wikipedia/commons/{digest[0]}/{digest[:2]}/{quote(name)}",
        f"https://commons.wikimedia.org/wiki/File:{quote(name)}",
    )


def imgflip_image(template_id, extension):
    alphabet = "0123456789abcdefghijklmnopqrstuvwxyz"
    code = ""
    while template_id:
        template_id, digit = divmod(template_id, 36)
        code = alphabet[digit] + code
    return f"https://i.imgflip.com/{code}.{extension}"


def normalize(source, destination, portrait):
    command = ["magick", f"{source}[0]", "-auto-orient", "-background", "none"]
    if destination.name == "solana-v1.png":
        command.extend(["-transparent", "#000000"])
    if portrait:
        command.extend([
            "-resize", "320x320^", "-gravity", "center", "-extent", "320x320",
            "(", "-size", "320x320", "xc:none", "-fill", "white",
            "-draw", "circle 159.5,159.5 159.5,1", ")", "-alpha", "on",
            "-compose", "DstIn", "-composite",
        ])
    command.extend(["-resize", "512x512>", "-strip", str(destination)])
    subprocess.run(command, check=True)


def collect(cache):
    popular = json.loads(download(MEME_API, cache, "memes.json").read_text())
    by_name = {template["name"]: template for template in popular["data"]["memes"]}

    solana = "https://raw.githubusercontent.com/solana-labs/token-list/main/assets/mainnet/So11111111111111111111111111111111111111112/logo.png"
    yield ("solana-v1", "Solana", "crypto", solana, "https://solana.com/branding", "", False)
    yield ("coingecko-v1", "CoinGecko", "crypto", COINGECKO_KIT,
           "https://brand.coingecko.com/resources/brand-kit", "", False)
    yield ("pump-fun-v1", "Pump.fun", "crypto",
           "https://assets.coingecko.com/coins/images/67164/standard/pump.jpg?1751949376",
           "https://www.coingecko.com/en/coins/pump-fun", "", False)

    for sticker_id, label, category, code in [
        ("flame-v1", "Fuego", "effects", "1f525"),
        ("orbit-v1", "Órbita", "bullish", "1fa90"),
        ("cobweb-v1", "Telaraña (Bajada)", "bearish", "1f578"),
        ("rocket-v1", "Cohete", "bullish", "1f680"),
        ("money-bag-v1", "Bolsa de dinero", "effects", "1f4b0"),
        ("chart-up-v1", "Mercado al alza", "effects", "1f4c8"),
        ("chart-down-v1", "Mercado a la baja", "effects", "1f4c9"),
        ("diamond-v1", "Manos de diamante", "effects", "1f48e"),
        ("wall-street-bull-v1", "Toro de Wall Street", "memes", "1f402"),
    ]:
        url = f"https://raw.githubusercontent.com/twitter/twemoji/v14.0.2/assets/72x72/{code}.png"
        yield (sticker_id, label, category, url, "https://twemoji.twitter.com/",
               "Twemoji by Twitter and contributors, CC BY 4.0", False)

    for sticker_id, label, filename, credit in [
        ("ronnie-coleman-v1", "Ronnie Coleman", "Ronnie Coleman 8 x Mr Olympia - 2009 - 3.png",
         "Photo by https://www.localfitness.com.au/ · CC BY-SA 3.0 · circular crop"),
        ("luka-doncic-v1", "Luka Dončić", "Luka Dončić and Marines, 2026 (cropped).jpg",
         "U.S. Embassy Ljubljana · public domain · circular crop"),
        ("jensen-huang-v1", "Jensen Huang", "Jensen Huang (cropped) (2024).jpg",
         "Peter Dasilva / European Commission · CC BY 4.0 · circular crop"),
        ("trump-v1", "Donald Trump", "Donald Trump official portrait, 2025 (headshot).jpg",
         "Daniel Torok · public domain · circular crop"),
    ]:
        url, source_page = commons(filename)
        yield (sticker_id, label, "memes", url, source_page, credit, True)

    for sticker_id, label, template_id, extension in [
        ("pepe-wojak-v1", "Pepe Wojak", 345790450, "png"),
        ("stonks-v1", "Stonks", 368512624, "png"),
        ("wojak-v1", "Wojak", 413074952, "png"),
        ("light-weight-baby-v1", "Light Weight Baby", 316783798, "jpg"),
        ("pepe-v1", "Pepe", 498490404, "png"),
        ("luka-meme-v1", "Luka Dončić (meme)", 524371451, "png"),
    ]:
        yield (sticker_id, label, "memes", imgflip_image(template_id, extension),
               f"https://imgflip.com/memetemplate/{template_id}", "", False)

    for sticker_id, name in [
        ("this-is-fine-v1", "This Is Fine"),
        ("doge-cheems-v1", "Buff Doge vs. Cheems"),
        ("do-something-v1", "c'mon do something"),
    ]:
        template = by_name.get(name)
        if template:
            yield (sticker_id, name, "memes", template["url"],
                   f"https://imgflip.com/memetemplate/{template['id']}", "", False)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache", type=Path, required=True)
    cache = parser.parse_args().cache
    cache.mkdir(parents=True, exist_ok=True)
    catalog_path = STICKERS / "catalog.json"
    catalog = {entry["id"]: entry for entry in json.loads(catalog_path.read_text())}
    failed = False

    with tempfile.TemporaryDirectory(prefix="plotrelay-stickers-") as scratch:
        work = Path(scratch)
        for sticker_id, label, category, url, source_page, credit, portrait in collect(cache):
            try:
                extension = Path(url.split("?")[0]).suffix
                source = download(url, cache, f"{sticker_id}{extension}")
                if extension == ".zip":
                    with zipfile.ZipFile(source) as kit:
                        symbol = kit.read("CG-GT Logos/CG/CG-Symbol@2x.png")
                    source = work / "coingecko.png"
                    source.write_bytes(symbol)
                target = work / f"{sticker_id}.png"
                normalize(source, target, portrait)
                shutil.copyfile(target, STICKERS / target.name)
            except (OSError, KeyError, zipfile.BadZipFile, subprocess.CalledProcessError) as error:
                print(f"{sticker_id}: {error}")
                failed = True
                continue

            entry = catalog.setdefault(sticker_id, {})
            entry.update(id=sticker_id, label=label, category=category, source=source_page)
            if credit:
                entry["credit"] = credit
            print(f"{sticker_id}: listo")

    catalog_path.write_text(json.dumps(list(catalog.values()), ensure_ascii=False, indent=2) + "\n")
    return int(failed)


if __name__ == "__main__":
    raise SystemExit(main())
