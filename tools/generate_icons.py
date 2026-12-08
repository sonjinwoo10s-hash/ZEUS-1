#!/usr/bin/env python3
"""
ZEUS Branding & Icon Generator
Converts the uploaded branding image into:
  - /assets/source/zeus_brand_source.webp (<2MB, quality=90)
  - /assets/logo.png (<2MB compressed PNG)
  - /assets/store/play_store_512.png (512x512)
  - app/src/main/res/drawable/zeus_brand_logo.png (512x512)
  - app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png & ic_launcher_round.png
  - Adaptive icon XMLs (ic_launcher.xml, ic_launcher_round.xml, foreground 66dp, gold->obsidian background)
"""

import argparse
import sys
from pathlib import Path

try:
    from PIL import Image, ImageDraw
except ImportError:
    print("Pillow is required. Install with: pip install Pillow", file=sys.stderr)
    sys.exit(1)

DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}

MAX_SOURCE_BYTES = 2 * 1024 * 1024  # 2 MB


def make_circle_icon(square_img: Image.Image) -> Image.Image:
    size = square_img.size[0]
    mask = Image.new("L", (size, size), 0)
    draw = ImageDraw.Draw(mask)
    draw.ellipse((0, 0, size - 1, size - 1), fill=255)
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(square_img.convert("RGBA"), (0, 0), mask)
    return out


def compress_source_webp(img: Image.Image, dest: Path) -> None:
    dest.parent.mkdir(parents=True, exist_ok=True)
    quality = 90
    work = img.convert("RGB")
    while quality >= 50:
        work.save(dest, format="WEBP", quality=quality, method=6)
        if dest.stat().st_size <= MAX_SOURCE_BYTES:
            print(f"Saved source WebP: {dest} ({dest.stat().st_size // 1024} KB, q={quality})")
            return
        quality -= 5
    work.thumbnail((1024, 1024), Image.Resampling.LANCZOS)
    work.save(dest, format="WEBP", quality=85, method=6)
    print(f"Saved downscaled source WebP: {dest} ({dest.stat().st_size // 1024} KB)")


def compress_logo_png(img: Image.Image, dest: Path) -> None:
    dest.parent.mkdir(parents=True, exist_ok=True)
    logo = img.resize((512, 512), Image.Resampling.LANCZOS).convert("RGBA")
    quantized = logo.quantize(colors=256, method=Image.Quantize.FASTOCTREE)
    quantized.save(dest, format="PNG", optimize=True)
    if dest.stat().st_size > MAX_SOURCE_BYTES:
        logo.thumbnail((384, 384), Image.Resampling.LANCZOS)
        logo.quantize(colors=256).save(dest, format="PNG", optimize=True)
    print(f"Saved README logo PNG: {dest} ({dest.stat().st_size // 1024} KB)")


def main() -> None:
    parser = argparse.ArgumentParser(description="Generate ZEUS launcher, logo, and store icons.")
    parser.add_argument(
        "--source",
        default="public/assets/aistudio/1796723794886_1ee3c4a7.jpg",
        help="Path to the uploaded branding source image.",
    )
    parser.add_argument(
        "--res-dir",
        default="app/src/main/res",
        help="Android res directory.",
    )
    args = parser.parse_args()

    src_path = Path(args.source)
    if not src_path.exists():
        fallback = Path("assets/source/zeus_brand_source.webp")
        if fallback.exists():
            src_path = fallback
        else:
            raise FileNotFoundError(f"Source image not found: {args.source}")

    img = Image.open(src_path).convert("RGBA")
    side = min(img.size)
    left = (img.width - side) // 2
    top = (img.height - side) // 2
    square = img.crop((left, top, left + side, top + side))

    compress_source_webp(square, Path("assets/source/zeus_brand_source.webp"))
    compress_logo_png(square, Path("assets/logo.png"))

    store_dir = Path("assets/store")
    store_dir.mkdir(parents=True, exist_ok=True)
    store_icon = square.resize((512, 512), Image.Resampling.LANCZOS)
    store_icon.save(store_dir / "play_store_512.png", format="PNG")

    res_dir = Path(args.res_dir)
    drawable_dir = res_dir / "drawable"
    drawable_dir.mkdir(parents=True, exist_ok=True)
    store_icon.save(drawable_dir / "zeus_brand_logo.png", format="PNG")

    for bucket, size in DENSITIES.items():
        mipmap_dir = res_dir / f"mipmap-{bucket}"
        mipmap_dir.mkdir(parents=True, exist_ok=True)
        resized = square.resize((size, size), Image.Resampling.LANCZOS)
        resized.save(mipmap_dir / "ic_launcher.png", format="PNG")
        make_circle_icon(resized).save(mipmap_dir / "ic_launcher_round.png", format="PNG")
        for old_webp in ("ic_launcher.webp", "ic_launcher_round.webp"):
            old_path = mipmap_dir / old_webp
            if old_path.exists():
                old_path.unlink()

    anydpi_dir = res_dir / "mipmap-anydpi-v26"
    anydpi_dir.mkdir(parents=True, exist_ok=True)
    adaptive_xml = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@drawable/ic_launcher_background" />\n'
        '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
        '</adaptive-icon>\n'
    )
    (anydpi_dir / "ic_launcher.xml").write_text(adaptive_xml, encoding="utf-8")
    (anydpi_dir / "ic_launcher_round.xml").write_text(adaptive_xml, encoding="utf-8")

    foreground_xml = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<layer-list xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <item\n'
        '        android:width="66dp"\n'
        '        android:height="66dp"\n'
        '        android:drawable="@drawable/zeus_brand_logo"\n'
        '        android:gravity="center" />\n'
        '</layer-list>\n'
    )
    (drawable_dir / "ic_launcher_foreground.xml").write_text(foreground_xml, encoding="utf-8")

    background_xml = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<shape xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:shape="rectangle">\n'
        '    <gradient\n'
        '        android:angle="315"\n'
        '        android:startColor="#D4AF37"\n'
        '        android:centerColor="#2A2110"\n'
        '        android:endColor="#0A0E1A"\n'
        '        android:type="linear" />\n'
        '</shape>\n'
    )
    (drawable_dir / "ic_launcher_background.xml").write_text(background_xml, encoding="utf-8")
    print("ZEUS icons and assets/logo.png generated successfully.")


if __name__ == "__main__":
    main()
