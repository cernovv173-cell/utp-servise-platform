# -*- coding: utf-8 -*-
"""High-resolution crops for visual print QA."""
import os

import pypdfium2 as pdfium
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
PDF = os.path.join(os.path.dirname(HERE), "docs", "Визитки-ЕНОТ-СЕРВИС-Енот.pdf")
OUT = os.path.join(HERE, "qa_crops")
DPI = 900
SCALE = DPI / 72
PX_MM = DPI / 25.4

CROPS = {
    "front_head": (0, 72.0, 7.5, 98.0, 31.0),
    "front_feet": (0, 72.0, 44.0, 98.0, 57.5),
    "front_type": (0, 7.0, 9.5, 75.0, 57.0),
    "back_contact": (1, 33.0, 7.5, 99.0, 55.0),
    "back_panel": (1, 7.0, 7.5, 34.0, 55.0),
}


def main():
    os.makedirs(OUT, exist_ok=True)
    doc = pdfium.PdfDocument(PDF)
    pages = {}
    for page_no in {v[0] for v in CROPS.values()}:
        pages[page_no] = doc[page_no].render(scale=SCALE).to_pil().convert("RGB")
    for name, (page_no, x0, y0, x1, y1) in CROPS.items():
        image = pages[page_no]
        box = tuple(int(round(v * PX_MM)) for v in (x0, y0, x1, y1))
        crop = image.crop(box)
        path = os.path.join(OUT, name + ".png")
        crop.save(path)
        print(name, crop.size, path)


if __name__ == "__main__":
    main()
