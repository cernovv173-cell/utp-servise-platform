# -*- coding: utf-8 -*-
import os
import pypdfium2 as pdfium

HERE = os.path.dirname(os.path.abspath(__file__))
PDF = os.path.join(os.path.dirname(HERE), "docs", "Визитки-ЕНОТ-СЕРВИС-Енот.pdf")
OUT = os.path.join(os.path.dirname(HERE), "сервис-ремонта-web", "public", "qa-pick", "tiles")
DPI = 900
PX = DPI / 25.4

TILES = {
    "head_edge": (0, 69.0, 8.0, 83.0, 24.0),
    "body_edge": (0, 66.0, 23.0, 80.0, 40.0),
    "feet": (0, 73.0, 43.0, 97.5, 57.5),
    "qr": (1, 75.0, 10.5, 95.0, 30.5),
    "phone": (1, 36.0, 40.0, 80.0, 52.5),
}

os.makedirs(OUT, exist_ok=True)
doc = pdfium.PdfDocument(PDF)
pages = {i: doc[i].render(scale=DPI / 72).to_pil().convert("RGB") for i in (0, 1)}
for name, (p, x0, y0, x1, y1) in TILES.items():
    box = tuple(int(round(v * PX)) for v in (x0, y0, x1, y1))
    crop = pages[p].crop(box)
    crop.save(os.path.join(OUT, name + ".png"))
    print(name, crop.size)
