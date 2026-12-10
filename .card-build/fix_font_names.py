# -*- coding: utf-8 -*-
"""Give every static Inter instance a unique PostScript name.

The instanced files all kept the original name table ("Inter-Regular"), so
ReportLab collapsed the five weights into a single embedded font. Unique
names make each weight a separate PDF font resource.
"""
import os

from fontTools.ttLib import TTFont

HERE = os.path.dirname(os.path.abspath(__file__))
STYLES = {
    400: ("Inter", "Regular", "Inter", "Regular", "Inter-Regular"),
    500: ("Inter", "Medium", "Inter Medium", "Regular", "Inter-Medium"),
    600: ("Inter", "SemiBold", "Inter SemiBold", "Regular", "Inter-SemiBold"),
    700: ("Inter", "Bold", "Inter Bold", "Regular", "Inter-Bold"),
    800: ("Inter", "ExtraBold", "Inter ExtraBold", "Regular", "Inter-ExtraBold"),
}
IDS = (1, 2, 3, 4, 6, 16, 17, 18, 20, 21, 22)


def main():
    for weight, (family, subfamily, full, typo_sub, ps_name) in STYLES.items():
        path = os.path.join(HERE, "Inter-%d.ttf" % weight)
        font = TTFont(path)
        name = font["name"]
        name.names = [n for n in name.names if n.nameID not in IDS]
        values = {
            1: family,
            2: subfamily,
            3: "%s;%s;1.0" % (ps_name, weight),
            4: full,
            6: ps_name,
            16: family,
            17: typo_sub,
        }
        for name_id, value in values.items():
            for platform, encoding, language in ((3, 1, 0x409), (1, 0, 0)):
                name.setName(value, name_id, platform, encoding, language)
        font.save(path)
        font.close()
        print(weight, ps_name)


if __name__ == "__main__":
    main()
