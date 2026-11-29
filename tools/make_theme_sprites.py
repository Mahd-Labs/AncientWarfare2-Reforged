#!/usr/bin/env python3
"""Writes the GUI sprites of the screen theme (core/gui/theme/Theme.java).

light/*: cut from the mod's own GUI textures (guibackgroundlarge.png, guibuttons1.png, guibuttons2.png), so the
light set draws what the screens drew before. Each nine-slice border is just under half the cut, because the old
renderer drew a size up to the cut from its four corners; a nine-slice clamps each border to half the drawn size,
which gives the same pixels, and the small middle is only tiled when a control is drawn larger than its cut.

dark/*: flat sprites in the colours of the command wheel (Theme.Colour, dark values).

usage: make_theme_sprites.py <repo-dir>
"""
import json
import os
import sys

from PIL import Image, ImageDraw

REPO = sys.argv[1] if len(sys.argv) > 1 else "."
GUI = os.path.join(REPO, "src/main/resources/assets/ancientwarfare/textures/gui")
OUT = os.path.join(GUI, "sprites")


def argb(v):
    return ((v >> 16) & 255, (v >> 8) & 255, v & 255, (v >> 24) & 255)


PANEL, PANEL_LINE = argb(0xF0101010), argb(0xFF707070)
TILE, TILE_HOVER, TILE_OFF = argb(0xFF283848), argb(0xFF406080), argb(0xFF262626)
EDGE, EDGE_OFF = argb(0xFFFFFFFF), argb(0xFF909090)
WELL, WELL_LINE = argb(0xFF1C1C1C), argb(0xFF4A4A4A)
TRACK, GOOD, LOW = argb(0xFF303030), argb(0xFF50B050), argb(0xFFC04040)
TXT, OFF_TXT = argb(0xFFFFFFFF), argb(0xFF808080)


def save(name, img, scaling=None):
    path = os.path.join(OUT, name + ".png")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path, optimize=True)
    meta = path + ".mcmeta"
    if scaling:
        with open(meta, "w") as f:
            json.dump({"gui": {"scaling": scaling}}, f, indent=2)
            f.write("\n")
    elif os.path.exists(meta):
        os.remove(meta)


def nine(w, h, left, top=None, right=None, bottom=None):
    top = left if top is None else top
    right = left if right is None else right
    bottom = top if bottom is None else bottom
    border = left if left == top == right == bottom else {"left": left, "top": top, "right": right, "bottom": bottom}
    return {"type": "nine_slice", "width": w, "height": h, "border": border}


def cut(sheet, x, y, w, h):
    return sheet.crop((x, y, x + w, y + h))


def light():
    bg = Image.open(os.path.join(GUI, "guibackgroundlarge.png")).convert("RGBA")
    b1 = Image.open(os.path.join(GUI, "guibuttons1.png")).convert("RGBA")
    b2 = Image.open(os.path.join(GUI, "guibuttons2.png")).convert("RGBA")
    # the screen panel: a 4 px bevel around one flat colour
    save("light/panel", cut(bg, 0, 0, 256, 240), nine(256, 240, 4))
    # tabs, drawn 16 high from a 24 high cut (the old renderer took the top and bottom 8 rows)
    for name, y in (("tab_top", 162), ("tab_top_on", 138), ("tab_bottom", 210), ("tab_bottom_on", 186)):
        save("light/" + name, cut(b1, 152, y, 104, 24), nine(104, 24, 50, 11))
    save("light/scroll_track", cut(b1, 80, 120, 40, 128), nine(40, 128, 19, 60))
    save("light/scroll_handle", cut(b1, 120, 120, 32, 128), nine(32, 128, 15, 60))
    save("light/bar_track", cut(b2, 0, 0, 256, 40), nine(256, 40, 126, 18))
    save("light/bar_fill", cut(b1, 152, 234, 104, 10), nine(104, 10, 50, 4))
    save("light/bar_fill_low", cut(b1, 152, 244, 104, 10), nine(104, 10, 50, 4))
    for name, y in (("item_toggle", 40), ("item_toggle_hover", 80), ("item_toggle_on", 120), ("item_toggle_on_hover", 160)):
        save("light/" + name, cut(b2, 0, y, 256, 40), nine(256, 40, 126, 18))
    for name, u in (("arrow_left_off", 170), ("arrow_left", 190), ("arrow_left_hover", 210),
                    ("arrow_right_off", 180), ("arrow_right", 200), ("arrow_right_hover", 220)):
        save("light/" + name, cut(b1, u, 121, 10, 16))


def box(w, h, fill, line=None):
    img = Image.new("RGBA", (w, h), fill)
    if line:
        ImageDraw.Draw(img).rectangle((0, 0, w - 1, h - 1), outline=line)
    return img


def dark():
    save("dark/panel", box(8, 8, PANEL, PANEL_LINE), nine(8, 8, 1))
    save("dark/tile", box(8, 8, TILE), nine(8, 8, 1))
    save("dark/tile_hover", box(8, 8, TILE_HOVER, EDGE), nine(8, 8, 1))
    save("dark/tile_off", box(8, 8, TILE_OFF), nine(8, 8, 1))
    save("dark/tile_on", box(8, 8, TILE_HOVER), nine(8, 8, 1))
    save("dark/tile_on_hover", box(8, 8, TILE_HOVER, EDGE), nine(8, 8, 1))
    save("dark/field", box(8, 8, WELL, WELL_LINE), nine(8, 8, 1))
    save("dark/slot", box(18, 18, WELL, WELL_LINE), nine(18, 18, 1))
    for name, line, on in (("checkbox", WELL_LINE, False), ("checkbox_hover", EDGE, False),
                           ("checkbox_on", WELL_LINE, True), ("checkbox_on_hover", EDGE, True)):
        img = box(16, 16, WELL, line)
        if on:
            ImageDraw.Draw(img).line([(4, 8), (7, 11), (12, 4)], fill=TXT, width=2)
        save("dark/" + name, img)
    for name, fill in (("tab_bottom", TILE_OFF), ("tab_bottom_on", PANEL)):
        img = Image.new("RGBA", (16, 16), fill)
        d = ImageDraw.Draw(img)
        d.line([(0, 0), (0, 15), (15, 15), (15, 0)], fill=PANEL_LINE)
        save("dark/" + name, img, nine(16, 16, 2, 0, 2, 2))
    save("dark/bar_track", box(4, 4, TRACK))
    save("dark/bar_fill", box(4, 4, GOOD))
    save("dark/bar_fill_low", box(4, 4, LOW))
    for side in ("left", "right"):
        for state, fill, mark in (("", TILE, TXT), ("_hover", TILE_HOVER, TXT), ("_off", TILE_OFF, OFF_TXT)):
            img = box(10, 16, fill, EDGE if state == "_hover" else None)
            pts = [(6, 4), (3, 8), (6, 12)] if side == "left" else [(3, 4), (6, 8), (3, 12)]
            ImageDraw.Draw(img).polygon(pts, fill=mark)
            save("dark/arrow_" + side + state, img)


light()
dark()
print("sprites written to", OUT)
