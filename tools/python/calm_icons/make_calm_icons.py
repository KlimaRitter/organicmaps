#!/usr/bin/env python3
"""Builds the soft round "calm" POI icons of the outdoors style from glyphs of the default icons.

Each icon is a muted round plaque with a soft shadow and a light glyph taken from an existing icon.
Run from the repo root; writes data/styles/default/{light,dark}/symbols/calm-*-m.svg.
"""
import re
import xml.etree.ElementTree as ET
from pathlib import Path

SVG = "http://www.w3.org/2000/svg"
ET.register_namespace("", SVG)
SYMBOLS = Path("data/styles/default")

# Plaque colors (light, dark) by group.
GROUPS = {
    "nature": ("#5E7A55", "#4C6345"),
    "water": ("#5A8CA6", "#466F85"),
    "hut": ("#8A6B57", "#6E5546"),
    "food": ("#AE8A4E", "#8A6D3C"),
    "sleep": ("#86708A", "#6A586E"),
    "sight": ("#A2694D", "#82533D"),
    "service": ("#6E7E8A", "#57646E"),
}

# name: (source icon, group)
ICONS = {
    "peak": ("peak-m", "nature"),
    "pass": ("mountain-pass-m", "nature"),
    "viewpoint": ("viewpoint-m", "nature"),
    "cave": ("cave-m", "nature"),
    "waterfall": ("waterfall-m", "water"),
    "water": ("drinking-water-m", "water"),
    "hut": ("alpine_hut-m", "hut"),
    "shelter": ("shelter-m", "hut"),
    "camp": ("campsite-m", "hut"),
    "food": ("restaurant-m", "food"),
    "cafe": ("cafe-m", "food"),
    "hotel": ("hotel-m", "sleep"),
    "castle": ("remains-m", "sight"),
    "sight": ("tourism-m", "sight"),
    "parking": ("parking-m", "service"),
    "toilets": ("toilets-m", "service"),
}

GLYPH_LIGHT = "#FFFFFF"
GLYPH_DARK = "#F2EEE6"


def tag(el):
    return el.tag.split("}")[-1]


def view_size(root):
    box = root.get("viewBox")
    return float(box.split()[2]) if box else float(root.get("width"))


def glyph(root, size, color):
    """The source's drawing with plaques and halos dropped and every paint turned to [color]."""
    for parent in list(root.iter()):
        for child in list(parent):
            name = tag(child)
            r = float(child.get("r", 0)) if name == "circle" else 0
            halo = child.get("opacity") not in (None, "1")
            if name in ("title", "desc", "metadata") or r >= size * 0.4 or (halo and name != "g"):
                parent.remove(child)
    for el in root.iter():
        for attr in ("fill", "stroke"):
            value = el.get(attr)
            if value and value != "none":
                el.set(attr, color)
        style = el.get("style")
        if style:
            el.set("style", re.sub(r"(fill|stroke):#[0-9a-fA-F]{3,6}", lambda m: f"{m.group(1)}:{color}", style))
    # Unpainted shapes default to black: paint them too.
    for el in root.iter():
        if tag(el) in ("path", "polygon", "rect", "circle", "ellipse") and el.get("fill") is None:
            inherited = el.get("stroke") is not None
            if not inherited:
                el.set("fill", color)
    return [c for c in root if tag(c) not in ("defs",)] + [c for c in root if tag(c) == "defs"]


def build(name, source, plaque, glyph_color, shadow):
    src = ET.parse(SYMBOLS / "light/symbols" / f"{source}.svg").getroot()
    size = view_size(src)
    had_plaque = any(tag(e) == "circle" and float(e.get("r", 0)) >= size * 0.4 for e in src.iter())
    parts = glyph(src, size, glyph_color)
    # Glyphs drawn on a plaque already leave room around them; bare glyphs fill their box.
    scale = (19.0 if had_plaque else 12.5) / size
    offset = 12 - size * scale / 2

    out = ET.Element(f"{{{SVG}}}svg", {"version": "1.1", "viewBox": "0 0 24 24", "width": "18", "height": "18"})
    ET.SubElement(out, f"{{{SVG}}}title").text = f"calm-{name}-m"
    for r, op in ((11.6, shadow * 0.5), (11.1, shadow)):
        ET.SubElement(out, f"{{{SVG}}}circle", {"cx": "12", "cy": "12.7", "r": str(r), "fill": "#000",
                                              "opacity": f"{op:.2f}"})
    ET.SubElement(out, f"{{{SVG}}}circle", {"cx": "12", "cy": "12", "r": "10.4", "fill": plaque})
    g = ET.SubElement(out, f"{{{SVG}}}g", {"transform": f"translate({offset:.3f} {offset:.3f}) scale({scale:.4f})"})
    for p in parts:
        g.append(p)
    return ET.tostring(out, encoding="unicode")


def main():
    for theme, glyph_color, shadow in (("light", GLYPH_LIGHT, 0.10), ("dark", GLYPH_DARK, 0.22)):
        for name, (source, group) in ICONS.items():
            plaque = GROUPS[group][0 if theme == "light" else 1]
            svg = build(name, source, plaque, glyph_color, shadow)
            (SYMBOLS / theme / "symbols" / f"calm-{name}-m.svg").write_text(
                '<?xml version="1.0" encoding="UTF-8"?>\n' + svg + "\n")


if __name__ == "__main__":
    main()
