# -*- coding: utf-8 -*-
"""Prepare print assets for the ENOT SERVICE mascot business card.

Builds a full-bleed CMYK JPEG background for the front side (brand gradient,
dot grid, teal glow) with the site hero mascot composited into it, plus a
CMYK head crop used inside the back-side logo tile. The background is built
natively in CMYK so the ink build stays under control for offset printing.
"""
import os

import numpy as np
from PIL import Image, ImageCms, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
DPI = 300
PX = DPI / 25.4

PAGE_W, PAGE_H = 104.0, 64.0
TRIM = (7.0, 7.0, 97.0, 57.0)  # top-left origin, mm

RGB_PROFILE = ImageCms.getOpenProfile(os.path.join(HERE, "srgb.icc"))
CMYK_PROFILE = ImageCms.getOpenProfile(os.path.join(HERE, "default_cmyk.icc"))
RGB2CMYK = ImageCms.buildTransform(
    RGB_PROFILE,
    CMYK_PROFILE,
    "RGB",
    "CMYK",
    renderingIntent=1,
    flags=ImageCms.Flags.BLACKPOINTCOMPENSATION,
)
CMYK2RGB = ImageCms.buildTransform(
    CMYK_PROFILE,
    RGB_PROFILE,
    "CMYK",
    "RGB",
    renderingIntent=1,
    flags=ImageCms.Flags.BLACKPOINTCOMPENSATION,
)

# brand builds (CMYK, 0..1)
INK_TOP = np.array([0.95, 0.78, 0.42, 0.58], np.float32)
INK_BOTTOM = np.array([0.92, 0.76, 0.42, 0.68], np.float32)
INK_GLOW = np.array([0.90, 0.55, 0.50, 0.30], np.float32)
INK_TEAL = np.array([0.62, 0.00, 0.36, 0.00], np.float32)
INK_SHADE = np.array([0.93, 0.80, 0.45, 0.72], np.float32)


def canvas_px():
    return int(round(PAGE_W * PX)), int(round(PAGE_H * PX))


def to_px(x_mm, y_mm):
    return x_mm * PX, y_mm * PX


def rgb2cmyk(image):
    return ImageCms.applyTransform(image.convert("RGB"), RGB2CMYK)


def rgb2cmyk_array(arr):
    """arr: HxWx3 uint8 -> HxWx4 uint8"""
    im = Image.fromarray(arr.astype(np.uint8), "RGB")
    return np.asarray(rgb2cmyk(im)).astype(np.float32)


def build_gradient(w, h):
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    u = xs / (w - 1)
    v = ys / (h - 1)  # 0 at top
    base = INK_TOP[None, None, :] * (1 - v)[..., None] + INK_BOTTOM[None, None, :] * v[..., None]
    # gentle diagonal opening toward the mascot side
    a = (u ** 2)[..., None] * (0.55 - 0.35 * v)[..., None] * 0.30
    base = base * (1 - a) + INK_GLOW[None, None, :] * a
    return np.clip(base, 0, 1)


def add_radial_glow(arr, center_mm, radius_mm, color, strength):
    h, w = arr.shape[:2]
    cx, cy = to_px(*center_mm)
    r = radius_mm * PX
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    d = np.sqrt((xs - cx) ** 2 + (ys - cy) ** 2) / r
    a = np.clip(1.0 - d, 0, 1) ** 2.2 * strength
    out = arr * (1 - a[..., None]) + np.asarray(color, np.float32)[None, None, :] * a[..., None]
    return out


def add_vignette(arr, strength=0.30):
    h, w = arr.shape[:2]
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    nx = (xs - w / 2) / (w / 2)
    ny = (ys - h / 2) / (h / 2)
    d = np.sqrt(nx ** 2 + ny ** 2) / np.sqrt(2)
    a = np.clip((d - 0.35) / 0.65, 0, 1) ** 2 * strength
    return arr * (1 - a[..., None]) + INK_SHADE[None, None, :] * a[..., None]


def add_dot_grid(arr, step_mm, radius_mm, color, alpha):
    h, w = arr.shape[:2]
    ss = 3  # supersampling for smooth dots
    layer = Image.new("L", (w * ss, h * ss), 0)
    d = ImageDraw.Draw(layer)
    step = step_mm * PX
    r = radius_mm * PX * ss
    y = step * 0.5
    while y < h:
        x = step * 0.5
        while x < w:
            d.ellipse(
                [x * ss - r, y * ss - r, x * ss + r, y * ss + r],
                fill=255,
            )
            x += step
        y += step
    mask = np.asarray(layer.resize((w, h), Image.LANCZOS)).astype(np.float32) / 255.0
    a = mask * alpha
    return arr * (1 - a[..., None]) + np.asarray(color, np.float32)[None, None, :] * a[..., None]


def add_arcs(arr, center_mm, radii_mm, color, alpha):
    h, w = arr.shape[:2]
    ss = 3
    layer = Image.new("L", (w * ss, h * ss), 0)
    d = ImageDraw.Draw(layer)
    cx, cy = to_px(*center_mm)
    for r_mm in radii_mm:
        r = r_mm * PX * ss
        wd = max(1, int(0.22 * PX * ss))
        d.arc(
            [cx * ss - r, cy * ss - r, cx * ss + r, cy * ss + r],
            start=0,
            end=90,
            fill=255,
            width=wd,
        )
    mask = np.asarray(layer.resize((w, h), Image.LANCZOS)).astype(np.float32) / 255.0
    a = mask * alpha
    return arr * (1 - a[..., None]) + np.asarray(color, np.float32)[None, None, :] * a[..., None]


def limit_ink(cmyk, limit=2.90):
    """Scale CMY down so the total area coverage stays printable."""
    c = cmyk[..., :3]
    k = cmyk[..., 3]
    total = c.sum(axis=-1) + k
    over = total > limit
    room = np.clip(limit - k, 1e-4, None)
    scale = np.where(over, room / np.clip(c.sum(axis=-1), 1e-4, None), 1.0)
    out = cmyk.copy()
    out[..., :3] = np.clip(c * scale[..., None], 0, 1)
    return out


def mascot_matte(image):
    """Return float alpha (1 = figure) for a subject on a flat background."""
    arr = np.asarray(image.convert("RGB")).astype(np.int16)
    bg = arr[0, 0]
    diff = np.abs(arr - bg).max(axis=2)
    low = diff <= 12
    seed = np.zeros_like(low)
    seed[0, :] = low[0, :]
    seed[-1, :] = low[-1, :]
    seed[:, 0] = low[:, 0]
    seed[:, -1] = low[:, -1]
    for _ in range(4000):
        nxt = seed.copy()
        nxt[1:, :] |= seed[:-1, :]
        nxt[:-1, :] |= seed[1:, :]
        nxt[:, 1:] |= seed[:, :-1]
        nxt[:, :-1] |= seed[:, 1:]
        nxt &= low
        if nxt.sum() == seed.sum():
            break
        seed = nxt
    alpha = Image.fromarray(((~seed) * 255).astype(np.uint8), "L")
    alpha = alpha.filter(ImageFilter.MaxFilter(3)).filter(ImageFilter.GaussianBlur(1.1))
    return np.asarray(alpha).astype(np.float32) / 255.0


def figure_bbox(alpha, threshold=0.5):
    ys, xs = np.nonzero(alpha > threshold)
    return xs.min(), ys.min(), xs.max() + 1, ys.max() + 1


def main():
    w, h = canvas_px()
    print("canvas", w, "x", h)

    src = Image.open(os.path.join(HERE, "mascot-a.png")).convert("RGB")
    alpha_full = mascot_matte(src)
    x0, y0, x1, y1 = figure_bbox(alpha_full)
    fig_w, fig_h = x1 - x0, y1 - y0
    print("figure bbox", (x0, y0, x1, y1), "size", fig_w, fig_h)

    # ---- front background -------------------------------------------------
    bg = build_gradient(w, h)
    bg = add_radial_glow(bg, (82.0, 32.0), 30.0, INK_GLOW, 0.45)
    bg = add_radial_glow(bg, (84.0, 55.0), 15.0, INK_GLOW, 0.18)
    bg = add_dot_grid(bg, 3.4, 0.22, INK_TEAL, 0.10)
    bg = add_vignette(bg, 0.30)

    # ---- place the mascot -------------------------------------------------
    target_h_mm = 46.5
    target_h_px = int(round(target_h_mm * PX))
    target_w_px = int(round(target_h_px * fig_w / fig_h))
    scale = target_h_px / fig_h
    print("placement", target_w_px, target_h_px, "mm", target_w_px / PX, target_h_mm)

    x_right_mm = 95.4
    y_bottom_mm = 56.4
    px_right = int(round(x_right_mm * PX))
    px_bottom = int(round(y_bottom_mm * PX))
    px_left = px_right - target_w_px
    px_top = px_bottom - target_h_px
    print("px box", px_left, px_top, px_right, px_bottom)

    fig = src.crop((x0, y0, x1, y1)).resize((target_w_px, target_h_px), Image.LANCZOS)
    a = Image.fromarray((alpha_full[y0:y1, x0:x1] * 255).astype(np.uint8), "L").resize(
        (target_w_px, target_h_px), Image.LANCZOS
    )
    alpha_canvas = np.zeros((h, w), np.float32)
    alpha_canvas[px_top:px_bottom, px_left:px_right] = np.asarray(a).astype(np.float32) / 255.0

    fig_canvas = np.zeros((h, w, 3), np.float32)
    fig_canvas[px_top:px_bottom, px_left:px_right] = np.asarray(fig).astype(np.float32)

    # CMYK composite: convert background and figure separately so the flat
    # source background never shows as a patch behind the character.
    fig_c = limit_ink(rgb2cmyk_array(np.clip(fig_canvas, 0, 255)) / 255.0)
    fig_c = fig_c * alpha_canvas[..., None]
    front_c = bg * (1 - alpha_canvas[..., None]) + fig_c
    front_c = limit_ink(front_c)
    front_u8 = np.clip(front_c * 255.0 + 0.5, 0, 255).astype(np.uint8)
    Image.fromarray(front_u8, "CMYK").save(
        os.path.join(HERE, "front_bg_cmyk.jpg"), quality=97, subsampling=0, dpi=(DPI, DPI)
    )
    preview = ImageCms.applyTransform(Image.fromarray(front_u8, "CMYK"), CMYK2RGB)
    preview.save(os.path.join(HERE, "front_bg_preview.png"))

    # ---- head crop for the back tile -------------------------------------
    band = int(fig_h * 0.30)
    ys, xs = np.nonzero(alpha_full[y0 : y0 + band, x0:x1] > 0.5)
    hx0, hx1 = x0 + xs.min(), x0 + xs.max() + 1
    print("head band x", hx0, hx1, "center", (hx0 + hx1) / 2)
    side = int(round((hx1 - hx0) * 1.16))
    cx = (hx0 + hx1) // 2
    top = y0 + int(fig_h * 0.015)
    left = cx - side // 2
    head = src.crop((left, top, left + side, top + side)).convert("RGB")
    head.save(os.path.join(HERE, "head_rgb.png"))
    head_c = rgb2cmyk(head)
    head_c.save(os.path.join(HERE, "head_cmyk.jpg"), quality=97, subsampling=0, dpi=(DPI, DPI))

    # diagnostics
    tac = front_c.sum(axis=2) * 100
    print("front TAC max %.0f mean %.1f p99 %.1f" % (tac.max(), tac.mean(), np.percentile(tac, 99)))
    print("front crop", front_c.shape)


if __name__ == "__main__":
    main()
