# -*- coding: utf-8 -*-
"""Render the card PDF to PNG for visual QA."""
import os
import sys

import pypdfium2 as pdfium

HERE = os.path.dirname(os.path.abspath(__file__))
PDF = os.path.join(os.path.dirname(HERE), "docs", "Визитки-ЕНОТ-СЕРВИС-Енот.pdf")


def main(scale=7.56):
    doc = pdfium.PdfDocument(PDF)
    px_per_mm = scale * 72 / 25.4
    for index in range(len(doc)):
        page = doc[index]
        image = page.render(scale=scale).to_pil()
        out = os.path.join(HERE, "page%d.png" % (index + 1))
        image.save(out)
        print(out, image.size)
        box = (
            int(7 * px_per_mm),
            int(7 * px_per_mm),
            int(97 * px_per_mm),
            int(57 * px_per_mm),
        )
        image.crop(box).save(os.path.join(HERE, "trim%d.png" % (index + 1)))


if __name__ == "__main__":
    main(float(sys.argv[1]) if len(sys.argv) > 1 else 7.56)
