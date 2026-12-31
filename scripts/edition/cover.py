#!/usr/bin/env python3
"""Turns a photograph into a story cover, with the real logo of whoever the story is about.

    python3 scripts/edition/cover.py photo.png cover.webp
    python3 scripts/edition/cover.py photo.png cover.webp --panel google,gemini [--ground "#FFFFFF"] [--right]
    python3 scripts/edition/cover.py photo.png cover.webp --tiles grok,claude

--panel puts large logos on a plain ground beside the photograph.
--tiles lays them over the top of the photograph, for a story about two sides.
Logos come from content/media/logos. They are never drawn by an image model, which gets them wrong.
"""
import argparse
from pathlib import Path

LOGOS = Path(__file__).resolve().parents[2] / "content/media/logos"
SIZE = (1600, 1000)
PANEL = 600
SEAM = 12


def logo(name, side):
    from PIL import Image
    path = next((p for p in (LOGOS / f"{name}.png", LOGOS / f"{name}.jpg") if p.exists()), None)
    if path is None:
        raise SystemExit(f"No logo called {name} in content/media/logos")
    image = Image.open(path).convert("RGBA")
    image = image.crop(image.getchannel("A").getbbox())
    scale = side / max(image.size)
    return image.resize((round(image.width * scale), round(image.height * scale)), Image.Resampling.LANCZOS)


def tile(name, side, ground="#FFFFFF"):
    """The logo on a rounded square, like an app icon."""
    from PIL import Image, ImageDraw
    mark = logo(name, round(side * 0.66))
    big = Image.new("L", (side * 4, side * 4))
    ImageDraw.Draw(big).rounded_rectangle((0, 0, side * 4 - 1, side * 4 - 1), side * 4 * 0.22, fill=255)
    out = Image.new("RGBA", (side, side), ground)
    # A logo that brings its own ground fills the tile with it.
    corner = Image.open(LOGOS / f"{name}.png").convert("RGBA").getpixel((2, 2)) if (LOGOS / f"{name}.png").exists() else (0, 0, 0, 0)
    if corner[3] == 255:
        out.paste(corner, (0, 0, side, side))
    out.alpha_composite(mark, ((side - mark.width) // 2, (side - mark.height) // 2))
    out.putalpha(big.resize((side, side), Image.Resampling.LANCZOS))
    return out


def compose(photo, panel=(), tiles=(), ground="#FFFFFF", right=False, focus=0.5):
    from PIL import Image, ImageFilter, ImageOps
    photo = ImageOps.exif_transpose(photo).convert("RGB")
    if panel:
        cover = Image.new("RGB", SIZE, "#FFFFFF")
        picture = ImageOps.fit(photo, (SIZE[0] - PANEL - SEAM, SIZE[1]), Image.Resampling.LANCZOS, centering=(focus, 0.5))
        cover.paste(picture, (0 if right else PANEL + SEAM, 0))
        left = SIZE[0] - PANEL if right else 0
        cover.paste(ground, (left, 0, left + PANEL, SIZE[1]))
        side = 400 if len(panel) == 1 else 320
        gap = 80
        top = (SIZE[1] - side * len(panel) - gap * (len(panel) - 1)) // 2
        for name in panel:
            mark = logo(name, side)
            cover.paste(mark, (left + (PANEL - mark.width) // 2, top + (side - mark.height) // 2), mark)
            top += side + gap
        return cover
    cover = ImageOps.fit(photo, SIZE, Image.Resampling.LANCZOS, centering=(focus, 0.5))
    if tiles:
        side = 270
        for index, name in enumerate(tiles):
            mark = tile(name, side)
            centre = SIZE[0] * (index + 0.5) / len(tiles) if len(tiles) > 1 else SIZE[0] - side / 2 - 60
            at = (round(centre - side / 2), 50)
            shadow = Image.new("RGBA", SIZE, (0, 0, 0, 0))
            shadow.paste((0, 0, 0, 110), (at[0], at[1] + 10), mark.getchannel("A"))
            cover = Image.alpha_composite(cover.convert("RGBA"), shadow.filter(ImageFilter.GaussianBlur(18)))
            cover.alpha_composite(mark, at)
        cover = cover.convert("RGB")
    return cover


def main():
    from PIL import Image
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("photo")
    parser.add_argument("cover")
    parser.add_argument("--panel", default="")
    parser.add_argument("--tiles", default="")
    parser.add_argument("--ground", default="#FFFFFF")
    parser.add_argument("--right", action="store_true", help="panel on the right")
    parser.add_argument("--focus", type=float, default=0.5, help="0 keeps the left of the photograph, 1 the right")
    args = parser.parse_args()
    names = lambda text: [n.strip() for n in text.split(",") if n.strip()]
    with Image.open(args.photo) as photo:
        compose(photo, names(args.panel), names(args.tiles), args.ground, args.right, args.focus).save(args.cover, "WEBP", quality=86, method=6)


if __name__ == "__main__":
    main()
