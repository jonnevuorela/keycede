#!/usr/bin/env python3
"""Generates Keycede launcher icons and Android TV banner."""
from PIL import Image, ImageDraw, ImageFont
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent / "app" / "res"
DOCS = Path(__file__).resolve().parent.parent / "docs"
BOLD = "/usr/share/fonts/noto/NotoSans-Bold.ttf"
REGULAR = "/usr/share/fonts/noto/NotoSans-Regular.ttf"

BG = (15, 17, 21, 255)
SURFACE = (25, 28, 34, 255)
WHITE = (245, 246, 248, 255)
DARK = (20, 23, 29, 255)
ACCENT = (127, 178, 255, 255)


def draw_keycap(canvas, x, y, size):
    """Draws a white keycap with two opposing (remap) arrows, on a supersampled canvas."""
    d = ImageDraw.Draw(canvas)
    r = size * 0.19
    d.rounded_rectangle([x, y, x + size, y + size], radius=r, fill=WHITE)
    pad = size * 0.24
    top_y = y + size * 0.38
    bot_y = y + size * 0.62
    left = x + pad
    right = x + size - pad
    width = max(2, int(size * 0.065))
    head = size * 0.11
    # Top arrow -> right
    d.line([left, top_y, right - head, top_y], fill=DARK, width=width)
    d.polygon([(right, top_y), (right - head * 1.35, top_y - head), (right - head * 1.35, top_y + head)], fill=DARK)
    # Bottom arrow <- left
    d.line([right, bot_y, left + head, bot_y], fill=DARK, width=width)
    d.polygon([(left, bot_y), (left + head * 1.35, bot_y - head), (left + head * 1.35, bot_y + head)], fill=DARK)


def render_icon(px):
    ss = px * 4
    canvas = Image.new("RGBA", (ss, ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(canvas)
    margin = ss * 0.04
    radius = ss * 0.22
    d.rounded_rectangle([margin, margin, ss - margin, ss - margin], radius=radius, fill=DARK)
    # subtle inner surface ring
    ring = ss * 0.012
    d.rounded_rectangle([margin + ring, margin + ring, ss - margin - ring, ss - margin - ring],
                        radius=radius - ring, outline=(42, 47, 58, 255), width=max(1, int(ss * 0.012)))
    key_size = ss * 0.56
    key_pos = (ss - key_size) / 2
    draw_keycap(canvas, key_pos, key_pos, key_size)
    return canvas.resize((px, px), Image.LANCZOS)


def render_banner(width=640, height=360):
    scale = 2
    w, h = width * scale, height * scale
    canvas = Image.new("RGBA", (w, h), BG)
    d = ImageDraw.Draw(canvas)
    # keycap on the left
    key_size = h * 0.44
    kx = w * 0.085
    ky = (h - key_size) / 2
    draw_keycap(canvas, kx, ky, key_size)
    # wordmark
    title_font = ImageFont.truetype(BOLD, int(h * 0.255))
    sub_font = ImageFont.truetype(REGULAR, int(h * 0.068))
    tx = w * 0.385
    title = "Keycede"
    bbox = d.textbbox((0, 0), title, font=title_font)
    th = bbox[3] - bbox[1]
    subtitle = "Remote button remapper"
    sbox = d.textbbox((0, 0), subtitle, font=sub_font)
    sh = sbox[3] - sbox[1]
    gap = h * 0.045
    total = th + gap + sh
    ty = (h - total) / 2 - bbox[1]
    d.text((tx, ty), title, font=title_font, fill=WHITE)
    sy = ty + bbox[1] + th + gap - sbox[1]
    d.text((tx, sy), subtitle, font=sub_font, fill=(163, 169, 181, 255))
    return canvas.resize((width, height), Image.LANCZOS).convert("RGB")


def render_card(width=1280, height=720):
    scale = 2
    w, h = width * scale, height * scale
    canvas = Image.new("RGBA", (w, h), BG)
    d = ImageDraw.Draw(canvas)
    key_size = h * 0.32
    kx = (w - key_size) / 2
    ky = h * 0.18
    draw_keycap(canvas, kx, ky, key_size)
    title_font = ImageFont.truetype(BOLD, int(h * 0.16))
    title = "Keycede"
    bbox = d.textbbox((0, 0), title, font=title_font)
    tw = bbox[2] - bbox[0]
    tx = (w - tw) / 2 - bbox[0]
    ty = h * 0.58 - bbox[1]
    d.text((tx, ty), title, font=title_font, fill=WHITE)
    return canvas.resize((width, height), Image.LANCZOS).convert("RGB")


def main():
    sizes = {
        "mipmap-mdpi": 48,
        "mipmap-hdpi": 72,
        "mipmap-xhdpi": 96,
        "mipmap-xxhdpi": 144,
        "mipmap-xxxhdpi": 192,
    }
    for folder, px in sizes.items():
        out = ROOT / folder / "ic_launcher.png"
        out.parent.mkdir(parents=True, exist_ok=True)
        render_icon(px).save(out)
    banner_dir = ROOT / "drawable-xhdpi"
    banner_dir.mkdir(parents=True, exist_ok=True)
    render_banner().save(banner_dir / "banner.png")
    DOCS.mkdir(parents=True, exist_ok=True)
    render_card().save(DOCS / "keycede.webp", format="WEBP", quality=90, method=6)
    print("icons, banner and docs/keycede.webp written")


if __name__ == "__main__":
    main()
