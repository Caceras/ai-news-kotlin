#!/usr/bin/env python3
"""Turns a photograph into a story cover. The photograph always fills the whole frame.

    python3 scripts/edition/cover.py photo.png cover.webp
    python3 scripts/edition/cover.py photo.png cover.webp --place google:1040,450,520 [--place claude:1220,700,230,-3]

--place puts a real logo on a blank surface that is already in the scene: a wall, a sign, a screen, the lid
of a laptop. The numbers are the middle (x, y), the longest side, and if needed a turn in degrees and a blur
for a surface out of focus. The logo takes the light, shadow and grain of the surface it sits on.

Never split the picture into photograph and logo, and never lay a logo box over it: the owner turned both down.
Logos come from content/media/logos. They are never drawn by an image model, which gets them wrong.
"""
import argparse
from pathlib import Path

LOGOS = Path(__file__).resolve().parents[2] / "content/media/logos"
SIZE = (1600, 1000)


def logo(name, side):
    from PIL import Image
    path = next((p for p in (LOGOS / f"{name}.png", LOGOS / f"{name}.jpg") if p.exists()), None)
    if path is None:
        raise SystemExit(f"No logo called {name} in content/media/logos")
    image = Image.open(path).convert("RGBA")
    image = image.crop(image.getchannel("A").getbbox())
    scale = side / max(image.size)
    return image.resize((round(image.width * scale), round(image.height * scale)), Image.Resampling.LANCZOS)


def place(cover, name, x, y, side, turn=0, blur=0):
    """Prints the logo on the surface at x, y: its colours are dimmed exactly as much as the surface is."""
    from PIL import Image, ImageChops, ImageFilter
    mark = logo(name, round(side)).rotate(turn, Image.Resampling.BICUBIC, expand=True)
    sheet = Image.new("RGBA", cover.size, (255, 255, 255, 0))
    sheet.paste(mark, (round(x - mark.width / 2), round(y - mark.height / 2)))
    alpha = sheet.getchannel("A")
    colour = Image.new("RGB", cover.size, "white")
    colour.paste(sheet.convert("RGB"), mask=alpha)
    # A sharp edge would look pasted on. Real ink and real lenses are a little softer.
    soft = ImageFilter.GaussianBlur(max(blur, 0.8))
    alpha, colour = alpha.filter(soft), colour.filter(soft)
    grey = cover.convert("L")
    box = (max(0, round(x - side / 2)), max(0, round(y - side / 2)), round(x + side / 2), round(y + side / 2))
    levels = sorted(grey.crop(box).tobytes())
    bright = max(1, levels[int(len(levels) * 0.95)])
    # Halfway to full light, so a logo on a grey surface keeps its colour.
    lift = 255 / (bright + (255 - bright) * 0.25)
    light = grey.point(lambda v: min(255, round(v * lift))).convert("RGB")
    return Image.composite(ImageChops.multiply(colour, light), cover, alpha)


def compose(photo, places=()):
    from PIL import Image, ImageOps
    cover = ImageOps.fit(ImageOps.exif_transpose(photo).convert("RGB"), SIZE, Image.Resampling.LANCZOS)
    for name, *numbers in places:
        cover = place(cover, name, *numbers)
    return cover


def spot(text):
    name, _, numbers = text.partition(":")
    values = [float(n) for n in numbers.split(",")]
    if not 3 <= len(values) <= 5:
        raise argparse.ArgumentTypeError("--place name:x,y,side[,turn[,blur]]")
    return (name, *values)


def main():
    from PIL import Image
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("photo")
    parser.add_argument("cover")
    parser.add_argument("--place", action="append", default=[], type=spot)
    args = parser.parse_args()
    with Image.open(args.photo) as photo:
        compose(photo, args.place).save(args.cover, "WEBP", quality=86, method=6)


if __name__ == "__main__":
    main()
