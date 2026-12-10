# -*- coding: utf-8 -*-
"""Build the ENOT SERVICE mascot business card (front + back, CMYK, 3 mm bleed)."""
import os

import qrcode
from reportlab.lib.colors import CMYKColor
from reportlab.lib.utils import ImageReader
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.pdfgen import canvas as rl_canvas
from pypdf import PdfReader, PdfWriter
from pypdf.generic import RectangleObject

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(os.path.dirname(HERE), "docs", "Визитки-ЕНОТ-СЕРВИС-Енот.pdf")

PT = 72 / 25.4
PAGE_W, PAGE_H = 104.0, 64.0
TRIM = (7.0, 7.0, 97.0, 57.0)      # left, top, right, bottom (mm, top-left origin)
BLEED = (4.0, 4.0, 100.0, 60.0)

SITE_URL = "https://xn----dtbhhbq0ahshee.xn--p1ai/"

# ---- palette -------------------------------------------------------------
NAVY = CMYKColor(1.00, 0.86, 0.45, 0.60)
NAVY_SOFT = CMYKColor(0.98, 0.82, 0.44, 0.48)
TEAL = CMYKColor(0.62, 0.00, 0.36, 0.00)
MINT = CMYKColor(0.48, 0.00, 0.28, 0.00)
WHITE = CMYKColor(0, 0, 0, 0)
INK_LIGHT = CMYKColor(0.10, 0.05, 0.02, 0.00)      # near-white text
GREY = CMYKColor(0.55, 0.34, 0.22, 0.02)
PAPER = CMYKColor(0.04, 0.02, 0.00, 0.00)          # #F4F7FB field
BLACK = CMYKColor(0, 0, 0, 1)


def y(top_mm):
    """top-left mm -> reportlab points from the bottom edge"""
    return (PAGE_H - top_mm) * PT


def x(mm):
    return mm * PT


def register_fonts():
    for weight in (400, 500, 600, 700, 800):
        pdfmetrics.registerFont(
            TTFont("Inter-%d" % weight, os.path.join(HERE, "Inter-%d.ttf" % weight))
        )


def tracked_width(text, font, size, tracking):
    w = pdfmetrics.stringWidth(text, font, size)
    return w + tracking * max(len(text) - 1, 0)


def draw_tracked(c, text, xmm, baseline_mm, font, size, tracking, color, align="left"):
    c.setFillColor(color)
    width = tracked_width(text, font, size, tracking)
    xpos = x(xmm)
    if align == "center":
        xpos -= width / 2
    elif align == "right":
        xpos -= width
    t = c.beginText()
    t.setTextOrigin(xpos, y(baseline_mm))
    t.setFont(font, size)
    t.setCharSpace(tracking)
    t.textOut(text)
    c.drawText(t)


def draw_text(c, text, xmm, baseline_mm, font, size, color, align="left"):
    draw_tracked(c, text, xmm, baseline_mm, font, size, 0, color, align)


def rounded(c, x_mm, y_top_mm, w_mm, h_mm, r_mm):
    p = c.beginPath()
    p.roundRect(x(x_mm), y(y_top_mm + h_mm), w_mm * PT, h_mm * PT, r_mm * PT)
    return p


# ---- front ---------------------------------------------------------------
FRONT = dict(
    left=11.6,
    eyebrow_base=15.4,
    title_size=24.4,
    title_1=26.6,
    title_2=35.4,
    rule_top=37.6,
    tag_size=8.3,
    tag_1=42.9,
    tag_2=47.1,
    site_base=53.4,
)


def draw_front(c):
    c.saveState()
    clip = c.beginPath()
    clip.rect(x(BLEED[0]), y(BLEED[3]), (BLEED[2] - BLEED[0]) * PT, (BLEED[3] - BLEED[1]) * PT)
    c.clipPath(clip, stroke=0, fill=0)
    c.drawImage(
        ImageReader(os.path.join(HERE, "front_bg_cmyk.jpg")),
        0,
        0,
        PAGE_W * PT,
        PAGE_H * PT,
        preserveAspectRatio=False,
        mask=None,
    )
    c.restoreState()

    draw_tracked(
        c, "СЕРВИС РЕМОНТА ТЕХНИКИ", FRONT["left"], FRONT["eyebrow_base"],
        "Inter-600", 5.55, 1.35, TEAL,
    )
    draw_text(c, "ЕНОТ", FRONT["left"] - 0.35, FRONT["title_1"],
              "Inter-800", FRONT["title_size"], WHITE)
    draw_text(c, "СЕРВИС", FRONT["left"] - 0.35, FRONT["title_2"],
              "Inter-800", FRONT["title_size"], WHITE)

    c.setFillColor(TEAL)
    c.rect(x(FRONT["left"]), y(FRONT["rule_top"] + 0.75),
           12.6 * PT, 0.75 * PT, stroke=0, fill=1)

    draw_text(c, "Ремонт компьютеров", FRONT["left"], FRONT["tag_1"],
              "Inter-500", FRONT["tag_size"], INK_LIGHT)
    draw_text(c, "и ноутбуков в Пушкино", FRONT["left"], FRONT["tag_2"],
              "Inter-500", FRONT["tag_size"], INK_LIGHT)

    draw_text(c, "сервис-ремонта.рф", FRONT["left"], FRONT["site_base"],
              "Inter-600", 7.4, TEAL)


# ---- back ----------------------------------------------------------------
BACK = dict(
    panel_r=31.6,
    stripe_w=0.9,
    tile_x=9.85,
    tile_top=13.2,
    tile_size=19.2,
    text_x=38.6,
)


def draw_qr(c, x_mm, y_top_mm, size_mm):
    qr = qrcode.QRCode(version=None, error_correction=qrcode.constants.ERROR_CORRECT_M, box_size=1, border=0)
    qr.add_data(SITE_URL)
    qr.make(fit=True)
    matrix = qr.get_matrix()
    n = len(matrix)
    module = size_mm / n
    c.setFillColor(BLACK)
    for row, cells in enumerate(matrix):
        for col, on in enumerate(cells):
            if on:
                c.rect(
                    x(x_mm + col * module),
                    y(y_top_mm + (row + 1) * module),
                    module * PT + 0.04,
                    module * PT + 0.04,
                    stroke=0,
                    fill=1,
                )
    return n, module


def draw_back(c):
    bx0, by0, bx1, by1 = BLEED
    bleed_h = (by1 - by0) * PT

    # light field, printed into the bleed
    c.setFillColor(PAPER)
    c.rect(x(bx0), y(by1), (bx1 - bx0) * PT, bleed_h, stroke=0, fill=1)

    # navy panel + teal seam, printed into the bleed
    c.setFillColor(NAVY)
    c.rect(x(bx0), y(by1), (BACK["panel_r"] - bx0) * PT, bleed_h, stroke=0, fill=1)
    c.setFillColor(TEAL)
    c.rect(x(BACK["panel_r"]), y(by1), BACK["stripe_w"] * PT, bleed_h, stroke=0, fill=1)

    # mascot tile
    tx, tsz = BACK["tile_x"], BACK["tile_size"]
    path = rounded(c, tx, BACK["tile_top"], tsz, tsz, 4.2)
    c.saveState()
    c.clipPath(path, stroke=0, fill=0)
    c.drawImage(ImageReader(os.path.join(HERE, "head_cmyk.jpg")),
                x(tx), y(BACK["tile_top"] + tsz), tsz * PT, tsz * PT,
                preserveAspectRatio=False, mask=None)
    c.restoreState()
    c.setStrokeColor(MINT)
    c.setLineWidth(0.45 * PT)
    c.drawPath(path, stroke=1, fill=0)

    cx = (TRIM[0] + BACK["panel_r"]) / 2
    draw_text(c, "ЕНОТ СЕРВИС", cx, 38.4, "Inter-800", 8.0, WHITE, align="center")
    c.setFillColor(TEAL)
    c.rect(x(cx - 4.4), y(41.9), 8.8 * PT, 0.6 * PT, stroke=0, fill=1)
    draw_text(c, "с 2008 года", cx, 46.6, "Inter-500", 6.3, GREY, align="center")

    # contact block
    tx0 = BACK["text_x"]
    draw_text(c, "КОНТАКТЫ", tx0, 21.0, "Inter-800", 13.2, NAVY)
    c.setFillColor(TEAL)
    c.rect(x(tx0), y(24.1), 11.4 * PT, 0.7 * PT, stroke=0, fill=1)
    draw_text(c, "Московская область", tx0, 29.6, "Inter-400", 7.0, GREY)
    draw_tracked(c, "ТЕЛЕФОН", tx0, 37.4, "Inter-600", 5.4, 1.25, TEAL)
    phone_w = pdfmetrics.stringWidth("+7 (977) 616-06-22", "Inter-800", 16.0) / PT
    print("phone width mm %.2f" % phone_w)
    draw_text(c, "+7 (977) 616-06-22", tx0 - 0.3, 44.6, "Inter-800", 16.0, NAVY)
    draw_text(c, "Ежедневно 8:30-21:30", tx0, 50.0, "Inter-400", 7.0, GREY)

    # QR
    qr_size = 16.0
    qx, qy = 77.0, 12.8
    n, module = draw_qr(c, qx, qy, qr_size)
    print("qr modules", n, "module mm %.3f" % module)


def draw_marks(c):
    c.setStrokeColor(BLACK)
    c.setLineWidth(0.18 * PT)
    c.setLineCap(0)
    inner, outer = 0.8, 3.4
    for xm in (TRIM[0], TRIM[2]):
        for (a, b) in ((inner, outer - 0.6), (PAGE_H - outer + 0.6, PAGE_H - inner)):
            c.line(x(xm), y(b), x(xm), y(a))
    for ym in (TRIM[1], TRIM[3]):
        for (a, b) in ((inner, outer - 0.6), (PAGE_W - outer + 0.6, PAGE_W - inner)):
            c.line(x(a), y(ym), x(b), y(ym))


def build():
    register_fonts()
    c = rl_canvas.Canvas(
        OUT,
        pagesize=(PAGE_W * PT, PAGE_H * PT),
        pageCompression=1,
        initialFontName="Inter-400",
        initialFontSize=7,
    )
    c.setTitle("ЕНОТ СЕРВИС — визитка")
    c.setAuthor("ЕНОТ СЕРВИС")
    c.setSubject("Визитная карточка 90x50 мм, вылеты 3 мм, CMYK")
    draw_front(c)
    draw_marks(c)
    c.showPage()
    draw_back(c)
    draw_marks(c)
    c.showPage()
    c.save()
    apply_boxes(OUT)


def apply_boxes(path):
    reader = PdfReader(path)
    writer = PdfWriter(clone_from=reader)
    for page in writer.pages:
        page.mediabox = RectangleObject([0, 0, PAGE_W * PT, PAGE_H * PT])
        page.trimbox = RectangleObject([TRIM[0] * PT, (PAGE_H - TRIM[3]) * PT,
                                        TRIM[2] * PT, (PAGE_H - TRIM[1]) * PT])
        page.bleedbox = RectangleObject([BLEED[0] * PT, (PAGE_H - BLEED[3]) * PT,
                                         BLEED[2] * PT, (PAGE_H - BLEED[1]) * PT])
    writer.add_metadata({
        "/Title": "ЕНОТ СЕРВИС — визитка",
        "/Author": "ЕНОТ СЕРВИС",
        "/Creator": "ЕНОТ СЕРВИС",
    })
    with open(path, "wb") as fh:
        writer.write(fh)


if __name__ == "__main__":
    build()
    print("written", OUT, os.path.getsize(OUT), "bytes")
