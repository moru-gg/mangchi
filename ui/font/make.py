"""make.py <PretendardVariable.woff2> <folder>: the two fonts of the screens, with our icons in one of them.

What the screens write themselves needs no more than this; names from elsewhere may, and then the game's own
font has the letter. Needs fonttools, brotli, picosvg and skia-pathops. Pretendard is on
https://github.com/orioncactus/pretendard/releases; ours were made of 1.3.9.
"""
import sys
import xml.etree.ElementTree as xml
from pathlib import Path

import pathops
from fontTools.pens.cu2quPen import Cu2QuPen
from fontTools.pens.recordingPen import DecomposingRecordingPen
from fontTools.pens.transformPen import TransformPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.subset import Options, Subsetter
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from picosvg.svg import SVG

BOX = 20
FIRST_ICON = 0xE000

LATIN = [
    *range(0x20, 0x7F), *range(0xA0, 0x180), *range(0x2010, 0x2028), 0x2030, 0x2032, 0x2033, 0x2039, 0x203A,
    0x20A9, 0x20AC, 0x2122, *range(0x2190, 0x219A), 0x2212, 0x2215, 0x2260, 0x2264, 0x2265, 0x25A0, 0x25B2, 0x25B6,
    0x25BC, 0x25C0, 0x25CB, 0x25CF, 0x2605, 0x2606, 0x2713, 0x2715, *range(0x3000, 0x3012), *range(0x3131, 0x3164),
    0x30FB, 0xFF0C, 0xFF01, 0xFF1F, 0xFF1A,
]
EVERY_SYLLABLE = range(0xAC00, 0xD7A4)
# The 2,350 of KS X 1001, which nearly everything that is written gets along with.
USUAL_SYLLABLES = [ord(bytes([row, cell]).decode("euc-kr")) for row in range(0xB0, 0xC9) for cell in range(0xA1, 0xFF)]

DROPPED = "GPOS GSUB GDEF STAT HVAR MVAR avar fvar vhea vmtx VORG BASE DSIG meta gasp".split()


def outline(icon):
    """An icon, which is drawn with lines, as the outlines that a font has."""
    svg = xml.tostring(icon, encoding="unicode").replace("<ns0:g", f'<svg viewBox="0 0 {BOX} {BOX}"', 1)
    svg = svg.replace("</ns0:g>", "</svg>").replace("ns0:", "").replace("xmlns:ns0", "xmlns")
    whole = pathops.Path()
    for shape in SVG.fromstring(svg).topicosvg().shapes():
        part = pathops.Path()
        pen = part.getPen()
        for command, places in shape.as_path().explicit_lines().absolute().expand_shorthand().arcs_to_cubics():
            points = list(zip(places[::2], places[1::2]))
            {"M": pen.moveTo, "L": pen.lineTo, "Q": pen.qCurveTo, "C": pen.curveTo, "Z": pen.closePath}[command](*points)
        # White takes away what lies below it.
        change = pathops.PathOp.DIFFERENCE if shape.fill == "#fff" else pathops.PathOp.UNION
        whole = pathops.op(whole, part, change, fix_winding=True)
    return whole


def add_icons(font, icons):
    """As letters from FIRST_ICON on, each in a square that stands on the line."""
    em, table, order = font["head"].unitsPerEm, font["glyf"], font.getGlyphOrder()
    for i, icon in enumerate(icons):
        pen = TTGlyphPen(None)
        outline(icon).draw(TransformPen(Cu2QuPen(pen, 1.0, reverse_direction=False), (em / BOX, 0, 0, -em / BOX, 0, em)))
        name = f"icon{i}"
        order.append(name)
        table[name] = pen.glyph()
        table[name].recalcBounds(table)
        font["hmtx"][name] = (em, table[name].xMin)
        for cmap in font["cmap"].tables:
            cmap.cmap[FIRST_ICON + i] = name
    font.setGlyphOrder(order)


def cut(source, weight, syllables, icons, out):
    font = TTFont(source, recalcTimestamp=False)
    font.flavor = None
    instantiateVariableFont(font, {"wght": weight}, inplace=True)
    options = Options(layout_features=[], hinting=False, name_IDs=[0, 1, 2, 3, 4, 5, 6, 13, 14], notdef_outline=True)
    options.drop_tables += DROPPED
    subset = Subsetter(options)
    subset.populate(unicodes=[*LATIN, *syllables])
    subset.subset(font)
    # Letters made of others are written out, so that whoever reads the file has to know one kind only.
    glyphs, table = font.getGlyphSet(), font["glyf"]
    for name in font.getGlyphOrder():
        if table[name].isComposite():
            pen, plain = DecomposingRecordingPen(glyphs), TTGlyphPen(None)
            glyphs[name].draw(pen)
            pen.replay(plain)
            table[name] = plain.glyph()
    add_icons(font, icons)
    # The licence keeps the name Pretendard for the font as it was.
    for name in font["name"].names:
        if name.nameID in (1, 3, 4, 6):
            name.string = f"MangchiUI-{weight}" if name.nameID == 6 else f"Mangchi UI {weight}"
    font.save(out)


source, folder = sys.argv[1], Path(sys.argv[2])
drawn = list(xml.parse(Path(__file__).with_name("icons.svg")).getroot())
cut(source, 400, EVERY_SYLLABLE, drawn, folder / "all-400.ttf")
cut(source, 600, USUAL_SYLLABLES, [], folder / "common-600.ttf")
