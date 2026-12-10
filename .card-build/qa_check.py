# -*- coding: utf-8 -*-
"""Print QA for the mascot business card PDF."""
import os
import re
import zlib

import numpy as np
import pdfplumber
import pypdfium2 as pdfium
import zxingcpp
from PIL import Image
from pypdf import PdfReader

HERE = os.path.dirname(os.path.abspath(__file__))
PDF = os.path.join(os.path.dirname(HERE), "docs", "Визитки-ЕНОТ-СЕРВИС-Енот.pdf")
PT = 72 / 25.4
MM = 1 / PT
EXPECTED = 90 * 50

ok = True


def check(label, condition, detail=""):
    global ok
    print(("PASS " if condition else "FAIL ") + label + ((" | " + detail) if detail else ""))
    if not condition:
        ok = False


reader = PdfReader(PDF)
check("pages == 2", len(reader.pages) == 2, str(len(reader.pages)))

for i, page in enumerate(reader.pages):
    mb = [float(v) * MM for v in page.mediabox]
    tb = [float(v) * MM for v in page.trimbox]
    bb = [float(v) * MM for v in page.bleedbox]
    check(
        "page %d media 104x64" % (i + 1),
        abs(mb[2] - mb[0] - 104) < 0.05 and abs(mb[3] - mb[1] - 64) < 0.05,
        "%.2f x %.2f" % (mb[2] - mb[0], mb[3] - mb[1]),
    )
    check(
        "page %d trim 90x50 at 7 mm" % (i + 1),
        all(abs(a - b) < 0.05 for a, b in zip(tb, [7, 7, 97, 57])),
        "%.2f %.2f %.2f %.2f" % tuple(tb),
    )
    check(
        "page %d bleed 96x56 at 4 mm" % (i + 1),
        all(abs(a - b) < 0.05 for a, b in zip(bb, [4, 4, 100, 60])),
        "%.2f %.2f %.2f %.2f" % tuple(bb),
    )
    check("page %d rotation 0" % (i + 1), int(page.rotation or 0) == 0)

    fonts = page["/Resources"].get("/Font", {})
    names = []
    for key, ref in fonts.items():
        font = ref.get_object()
        base = str(font.get("/BaseFont", ""))
        desc = font.get("/FontDescriptor")
        embedded = False
        if desc is not None:
            desc = desc.get_object()
            embedded = any(k in desc for k in ("/FontFile", "/FontFile2", "/FontFile3"))
        names.append(base)
        check(
            "page %d font %s embedded" % (i + 1, base),
            embedded and "Inter" in base,
            "embedded=%s" % embedded,
        )
    check("page %d no Helvetica" % (i + 1), not any("Helvetica" in n for n in names), str(names))

    data = page.get_contents().get_data()
    text = data.decode("latin-1", "replace")
    check("page %d no RGB rg/RG" % (i + 1), not re.search(r"(?<![A-Za-z])(rg|RG)(?![A-Za-z])", text))
    check("page %d no grey g/G" % (i + 1), not re.search(r"(?<![A-Za-z])(g|G)(?![A-Za-z])", text))
    check("page %d no uncalibrated sc/scn" % (i + 1), not re.search(r"(?<![A-Za-z])(sc|scn)(?![A-Za-z])", text))
    check("page %d uses CMYK k/K" % (i + 1), bool(re.search(r"(?<![A-Za-z])(k|K)(?![A-Za-z])", text)))
    check("page %d no ICCBased" % (i + 1), "/ICCBased" not in str(page["/Resources"]))

    xobjects = page["/Resources"].get("/XObject", {})
    for key, ref in xobjects.items():
        obj = ref.get_object()
        if obj.get("/Subtype") == "/Image":
            cs = str(obj.get("/ColorSpace"))
            check("page %d image %s DeviceCMYK" % (i + 1, key), "DeviceCMYK" in cs, cs)

with pdfplumber.open(PDF) as pdf:
    for i, page in enumerate(pdf.pages):
        words = page.extract_words(use_text_flow=False, keep_blank_chars=False, extra_attrs=["fontname", "size"])
        outside = []
        for w in words:
            x0 = float(w["x0"]) * MM
            x1 = float(w["x1"]) * MM
            top = float(w["top"]) * MM
            bottom = float(w["bottom"]) * MM
            if x0 < 7.2 or x1 > 96.8 or top < 7.2 or bottom > 56.8:
                outside.append((w["text"], round(x0, 2), round(x1, 2), round(top, 2), round(bottom, 2)))
        check("page %d text inside trim" % (i + 1), not outside, str(outside))
        ordered = list(dict.fromkeys(w["text"] for w in words))
        print("  page %d text: %s" % (i + 1, " | ".join(ordered)))

# QR decode
doc = pdfium.PdfDocument(PDF)
page = doc[1]
scale = 1200 / 72
image = page.render(scale=scale).to_pil().convert("RGB")
px_mm = 1200 / 25.4
qr_box_mm = (77.5 - 2.0, 12.8 - 2.0, 93.5 + 2.0, 28.8 + 2.0)
crop = image.crop(tuple(int(round(v * px_mm)) for v in qr_box_mm))
crop.save(os.path.join(HERE, "qa_qr_crop.png"))
results = zxingcpp.read_barcodes(crop)
values = [r.text for r in results if r.valid]
check(
    "QR decodes to site",
    "https://xn----dtbhhbq0ahshee.xn--p1ai/" in values,
    str(values),
)

# raster ink coverage
for name in ("front_bg_cmyk.jpg", "head_cmyk.jpg"):
    im = Image.open(os.path.join(HERE, name)).convert("CMYK")
    arr = np.asarray(im).astype(np.float32) / 255.0
    tac = arr.sum(axis=2) * 100
    print("%s TAC max %.0f mean %.1f p99 %.1f" % (name, tac.max(), tac.mean(), np.percentile(tac, 99)))
    if name == "head_cmyk.jpg":
        check("head TAC <= 300", tac.max() <= 302, "max %.0f" % tac.max())
    else:
        check("front TAC <= 300", tac.max() <= 302, "max %.0f" % tac.max())

print("RESULT:", "PASS" if ok else "FAIL")
