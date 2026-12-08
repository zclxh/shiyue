#!/usr/bin/env python3
"""Generate legacy launcher PNGs matching the adaptive vector icon."""
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent
SIZES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
ACID = (216, 244, 85, 255)
INK = (21, 22, 15, 255)
PAPER = (241, 242, 234, 255)


def draw(size: int) -> Image.Image:
    scale = 8
    s = size * scale
    img = Image.new("RGBA", (s, s), ACID)
    d = ImageDraw.Draw(img)
    # Rounded ink page block, matching the adaptive foreground.
    x0, y0, x1, y1 = s * 0.29, s * 0.23, s * 0.71, s * 0.85
    d.rounded_rectangle([x0, y0, x1, y1], radius=s * 0.055, fill=INK)
    px0, py0, px1, py1 = s * 0.39, s * 0.35, s * 0.64, s * 0.74
    d.rectangle([px0, py0, px1, py1], fill=PAPER)
    for i in range(3):
        top = s * (0.43 + i * 0.09)
        width = 0.17 if i < 2 else 0.12
        d.rectangle([s * 0.45, top, s * (0.45 + width), top + s * 0.032], fill=INK)
    # Acid bookmark pulled out of the page.
    d.polygon([(s * 0.70, s * 0.23), (s * 0.79, s * 0.23), (s * 0.79, s * 0.49),
               (s * 0.745, s * 0.445), (s * 0.70, s * 0.49)], fill=ACID)
    return img.resize((size, size), Image.LANCZOS)


def main() -> None:
    for density, size in SIZES.items():
        folder = ROOT / "res" / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        draw(size).save(folder / "ic_launcher.png")
    print("Generated", ", ".join(SIZES))


if __name__ == "__main__":
    main()
