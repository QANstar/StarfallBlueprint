"""Generate textures, articulated JSON rigs, 3D preview sheets, and summon icons for the 10 Best hostile legion units.

Zero external dependencies (pure Python stdlib + per-pixel Z-buffered 3D rasterizer + PNG encoder).

Run from repository root:
    python tools/generate_best_legion_visuals.py
Optional preview output:
    python tools/generate_best_legion_visuals.py --preview-dir <dir>
"""
from __future__ import annotations

import argparse
import json
import math
import random
import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/starfall_blueprint"
RIGS = ASSETS / "rigs"
ENTITY_TEX = ASSETS / "textures/entity"
ITEM_TEX = ASSETS / "textures/item"
ITEM_MODELS = ASSETS / "models/item"


def clamp(v: int) -> int:
    return 0 if v < 0 else (255 if v > 255 else v)


# ---------------------------------------------------------------------------
# 0. Pure-Python RGBA Canvas & PNG Encoder (zero external deps)
# ---------------------------------------------------------------------------

class Canvas:
    __slots__ = ("w", "h", "data")

    def __init__(self, w: int, h: int, bg: tuple[int, int, int, int] = (0, 0, 0, 0)):
        self.w = w
        self.h = h
        self.data = bytearray(bytes(bg) * (w * h))

    def get(self, x: int, y: int) -> tuple[int, int, int, int]:
        i = (y * self.w + x) * 4
        d = self.data
        return (d[i], d[i + 1], d[i + 2], d[i + 3])

    def put(self, x: int, y: int, col: tuple[int, int, int, int]) -> None:
        if 0 <= x < self.w and 0 <= y < self.h:
            i = (y * self.w + x) * 4
            d = self.data
            d[i] = col[0]; d[i + 1] = col[1]; d[i + 2] = col[2]; d[i + 3] = col[3]

    def blend(self, x: int, y: int, col: tuple[int, int, int, int]) -> None:
        if not (0 <= x < self.w and 0 <= y < self.h):
            return
        sa = col[3]
        if sa == 0:
            return
        i = (y * self.w + x) * 4
        d = self.data
        if sa == 255 or d[i + 3] == 0:
            d[i] = col[0]; d[i + 1] = col[1]; d[i + 2] = col[2]; d[i + 3] = sa
            return
        da = d[i + 3]
        inv = 255 - sa
        oa = sa + (da * inv + 127) // 255
        d[i]     = (col[0] * sa + d[i]     * inv + 127) // 255
        d[i + 1] = (col[1] * sa + d[i + 1] * inv + 127) // 255
        d[i + 2] = (col[2] * sa + d[i + 2] * inv + 127) // 255
        d[i + 3] = oa

    def rect(self, x0: int, y0: int, x1: int, y1: int, col: tuple[int, int, int, int]) -> None:
        x0 = max(0, x0); y0 = max(0, y0)
        x1 = min(self.w - 1, x1); y1 = min(self.h - 1, y1)
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.put(x, y, col)

    def box_outline(self, x0: int, y0: int, x1: int, y1: int, col: tuple[int, int, int, int], w: int = 1) -> None:
        for k in range(w):
            for x in range(x0 + k, x1 - k + 1):
                self.put(x, y0 + k, col)
                self.put(x, y1 - k, col)
            for y in range(y0 + k, y1 - k + 1):
                self.put(x0 + k, y, col)
                self.put(x1 - k, y, col)

    def line(self, x0: int, y0: int, x1: int, y1: int, col: tuple[int, int, int, int]) -> None:
        dx = abs(x1 - x0); dy = -abs(y1 - y0)
        sx = 1 if x0 < x1 else -1; sy = 1 if y0 < y1 else -1
        err = dx + dy
        while True:
            self.put(x0, y0, col)
            if x0 == x1 and y0 == y1:
                break
            e2 = 2 * err
            if e2 >= dy:
                err += dy; x0 += sx
            if e2 <= dx:
                err += dx; y0 += sy

    def paste(self, src: "Canvas", ox: int, oy: int, alpha_blend: bool = True) -> None:
        for y in range(src.h):
            dy = oy + y
            if dy < 0 or dy >= self.h:
                continue
            for x in range(src.w):
                dx = ox + x
                if dx < 0 or dx >= self.w:
                    continue
                c = src.get(x, y)
                if alpha_blend:
                    self.blend(dx, dy, c)
                else:
                    self.put(dx, dy, c)

    def bbox(self) -> tuple[int, int, int, int] | None:
        minx, miny, maxx, maxy = self.w, self.h, -1, -1
        d = self.data
        for y in range(self.h):
            row = y * self.w
            for x in range(self.w):
                if d[(row + x) * 4 + 3] > 0:
                    if x < minx: minx = x
                    if x > maxx: maxx = x
                    if y < miny: miny = y
                    if y > maxy: maxy = y
        return None if maxx < 0 else (minx, miny, maxx + 1, maxy + 1)

    def crop(self, box: tuple[int, int, int, int]) -> "Canvas":
        x0, y0, x1, y1 = box
        out = Canvas(x1 - x0, y1 - y0)
        for y in range(out.h):
            s = ((y0 + y) * self.w + x0) * 4
            t = y * out.w * 4
            out.data[t:t + out.w * 4] = self.data[s:s + out.w * 4]
        return out

    def resize_nearest(self, nw: int, nh: int) -> "Canvas":
        out = Canvas(nw, nh)
        for y in range(nh):
            sy = (y * self.h) // nh
            for x in range(nw):
                sx = (x * self.w) // nw
                out.put(x, y, self.get(sx, sy))
        return out

    def resize_box(self, nw: int, nh: int) -> "Canvas":
        """Area-averaging downsample with premultiplied alpha for crisp miniature sprites."""
        out = Canvas(nw, nh)
        sx_step = self.w / nw
        sy_step = self.h / nh
        for y in range(nh):
            y0 = int(y * sy_step); y1 = max(y0 + 1, int(math.ceil((y + 1) * sy_step)))
            y1 = min(self.h, y1)
            for x in range(nw):
                x0 = int(x * sx_step); x1 = max(x0 + 1, int(math.ceil((x + 1) * sx_step)))
                x1 = min(self.w, x1)
                ar = ag = ab = aa = cnt = 0
                for py in range(y0, y1):
                    for px in range(x0, x1):
                        r, g, b, a = self.get(px, py)
                        ar += r * a; ag += g * a; ab += b * a; aa += a; cnt += 1
                if aa > 0 and cnt > 0:
                    avg_a = aa // cnt
                    out.put(x, y, (clamp(ar // aa), clamp(ag // aa), clamp(ab // aa), avg_a))
        return out

    def save_png(self, path: Path) -> None:
        raw = bytearray()
        stride = self.w * 4
        for y in range(self.h):
            raw.append(0)
            row = y * stride
            raw.extend(self.data[row:row + stride])

        def chunk(tag: bytes, payload: bytes) -> bytes:
            crc = zlib.crc32(tag + payload) & 0xFFFFFFFF
            return struct.pack(">I", len(payload)) + tag + payload + struct.pack(">I", crc)

        ihdr = struct.pack(">IIBBBBB", self.w, self.h, 8, 6, 0, 0, 0)
        idat = zlib.compress(bytes(raw), 9)
        png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", idat) + chunk(b"IEND", b"")
        path.write_bytes(png)


# Compact 3x5 bitmap font for preview labels
FONT_3X5 = {
    "A": ("010","101","111","101","101"), "B": ("110","101","110","101","110"),
    "C": ("011","100","100","100","011"), "D": ("110","101","101","101","110"),
    "E": ("111","100","110","100","111"), "F": ("111","100","110","100","100"),
    "G": ("011","100","101","101","011"), "H": ("101","101","111","101","101"),
    "I": ("111","010","010","010","111"), "J": ("001","001","001","101","010"),
    "K": ("101","101","110","101","101"), "L": ("100","100","100","100","111"),
    "M": ("101","111","111","101","101"), "N": ("110","101","101","101","101"),
    "O": ("010","101","101","101","010"), "P": ("110","101","110","100","100"),
    "Q": ("010","101","101","011","001"), "R": ("110","101","110","101","101"),
    "S": ("011","100","010","001","110"), "T": ("111","010","010","010","010"),
    "U": ("101","101","101","101","111"), "V": ("101","101","101","101","010"),
    "W": ("101","101","111","111","101"), "X": ("101","101","010","101","101"),
    "Y": ("101","101","010","010","010"), "Z": ("111","001","010","100","111"),
    "0": ("111","101","101","101","111"), "1": ("010","110","010","010","111"),
    "2": ("110","001","010","100","111"), "3": ("110","001","010","001","110"),
    "4": ("101","101","111","001","001"), "5": ("111","100","110","001","110"),
    "6": ("011","100","111","101","111"), "7": ("111","001","010","010","010"),
    "8": ("111","101","111","101","111"), "9": ("111","101","111","001","110"),
    ".": ("000","000","000","000","010"), "-": ("000","000","111","000","000"),
    "_": ("000","000","000","000","111"), "(": ("010","100","100","100","010"),
    ")": ("010","001","001","001","010"), ":": ("000","010","000","010","000"),
    "=": ("000","111","000","111","000"), "+": ("000","010","111","010","000"),
    " ": ("000","000","000","000","000"),
}

def draw_text(canvas: Canvas, x: int, y: int, text: str, col: tuple[int, int, int, int]) -> None:
    cx = x
    for ch in text.upper():
        g = FONT_3X5.get(ch, FONT_3X5[" "])
        for ry, row in enumerate(g):
            for rx, bit in enumerate(row):
                if bit == "1":
                    canvas.put(cx + rx, y + ry, col)
        cx += 4


# ---------------------------------------------------------------------------
# 1. Unified "失控机械军团" 128x256 8-stripe entity texture + emissive glow
#    0: Weathered dark slate-grey heavy armor
#    1: Worn bare old iron / machined steel (hydraulics/saws/drills/barrels)
#    2: Deep charcoal frame & exposed cables
#    3: Oxidized rust-red armor plate
#    4: Weathered dark-orange warning armor + hazard band
#    5: Molten red-orange core / slag tank [EMISSIVE]
#    6: Dark armored visor / ribbed treads
#    7: Crimson red scanner optic / beacon [EMISSIVE]
# ---------------------------------------------------------------------------

def build_legion_textures() -> tuple[Canvas, Canvas]:
    rng = random.Random(4096)
    base = Canvas(128, 256, (0, 0, 0, 255))
    glow = Canvas(128, 256, (0, 0, 0, 0))

    stripes = [
        (64, 70, 76),     # 0: dark slate grey armor
        (146, 152, 156),  # 1: worn old iron / bare steel
        (36, 39, 44),     # 2: deep charcoal frame / hydraulics housing
        (134, 54, 46),    # 3: rust-red weathered armor
        (194, 104, 38),   # 4: weathered dark-orange industrial accent
        (248, 114, 34),   # 5: molten red-orange energy core / slag [EMISSIVE]
        (28, 32, 38),     # 6: dark armored glass / tread ribs
        (246, 46, 42),    # 7: crimson scanner eye / warning beacon [EMISSIVE]
    ]

    for idx, (r, g, b) in enumerate(stripes):
        y0 = idx * 32
        for ly in range(32):
            for x in range(128):
                n = rng.randint(-6, 6)
                if idx in (0, 1, 3, 4):
                    tx, ty = x % 16, ly % 16
                    if tx == 0 or ty == 0:
                        n += 14
                    elif tx == 15 or ty == 15:
                        n -= 22
                    elif tx in (2, 13) and ty in (2, 13):
                        n += 24 if (tx == 2 and ty == 2) else -18
                    if (x + ly * 2) % 37 == 0 and tx not in (0, 15):
                        n += 16
                    if idx == 3 and (x * 3 + ly) % 29 == 0:
                        n -= 14
                    if idx == 4 and 20 <= ly <= 29:
                        if ((x + ly) // 4) % 2 == 0:
                            base.put(x, y0 + ly, (clamp(44 + n // 2), clamp(44 + n // 2), clamp(48 + n // 2), 255))
                            continue
                    if idx == 1:
                        n += 8 if ly % 4 == 1 else (-6 if ly % 4 == 3 else 0)
                    base.put(x, y0 + ly, (clamp(r + n), clamp(g + n), clamp(b + n), 255))
                elif idx == 2:
                    rib = -8 if (ly % 4 == 0 or x % 8 == 0) else 5
                    base.put(x, y0 + ly, (clamp(r + n // 2 + rib), clamp(g + n // 2 + rib), clamp(b + n // 2 + rib), 255))
                elif idx == 6:
                    diag = (x + ly) % 16
                    s = 14 if diag in (0, 1, 2) else (-10 if ly % 4 == 0 else 0)
                    base.put(x, y0 + ly, (clamp(r + n // 2 + s), clamp(g + n // 2 + s), clamp(b + n // 2 + s), 255))
                elif idx == 5:
                    band = 24 if (ly % 6 in (2, 3)) else (-18 if ly % 6 == 0 else 4)
                    col = (clamp(r + band + n // 2), clamp(g + int(band * 1.4) + n // 2), clamp(b + max(0, band) + n // 3), 255)
                    base.put(x, y0 + ly, col)
                    glow.put(x, y0 + ly, col)
                elif idx == 7:
                    band = 20 if (ly % 8 in (3, 4)) else -10
                    col = (clamp(r + band), clamp(g + (26 if band > 0 else -8)), clamp(b + (18 if band > 0 else -6)), 255)
                    base.put(x, y0 + ly, col)
                    glow.put(x, y0 + ly, col)

    # Subtle weathered battle scuffs & weld seams on dark grey & rust armor stripes
    for y_off, sc_hi, sc_lo in ((0, (96, 104, 112, 255), (42, 46, 52, 255)),
                                 (96, (168, 86, 74, 255), (92, 34, 28, 255))):
        for sx, sy, dx, dy in ((18, 5, 4, 2), (52, 19, 5, 2), (86, 8, 3, 2), (110, 22, 4, 1)):
            base.line(sx, y_off + sy, sx + dx, y_off + sy + dy, sc_hi)
            base.line(sx, y_off + sy + 1, sx + dx, y_off + sy + dy + 1, sc_lo)

    return base, glow


# ---------------------------------------------------------------------------
# 2. Articulated Rig Definitions (10 New Hostile Best Units)
# ---------------------------------------------------------------------------

S_ARMOR = 0
S_IRON  = 1
S_FRAME = 2
S_RUST  = 3
S_ORNG  = 4
S_CORE  = 5
S_DARK  = 6
S_EYE   = 7


def joint(name: str, parent: str, pivot: list[float], rot: list[float], boxes: list[list[float]]) -> dict:
    return {
        "name": name,
        "parent": parent,
        "pivot": [round(v, 3) for v in pivot],
        "rotation": [round(v, 3) for v in rot],
        "boxes": [[int(b[0])] + [round(v, 3) for v in b[1:]] for b in boxes],
    }


def rig_saw_spider() -> list[dict]:
    """锯蛛 best_saw_spider: 0.90 x 0.65 (scale 1.0)."""
    parts = []
    parts.append(joint("body", "root", [0, 16.95, 0], [0, 0, 0], [
        [S_FRAME, -4.5, -2.0, -5.0, 9.0, 3.8, 10.0],
        [S_ARMOR, -5.2, -3.2, -4.2, 10.4, 2.2, 8.2],
        [S_RUST,  -4.0, -3.8, -3.0, 8.0, 1.2, 6.4],
        [S_ORNG,  -4.8, -2.4, -5.4, 9.6, 1.2, 1.4],
        [S_IRON,  -5.4, -0.8, -2.5, 10.8, 1.0, 5.0],
    ]))
    parts.append(joint("head", "body", [0, -1.6, -5.0], [6, 0, 0], [
        [S_ARMOR, -3.2, -1.6, -2.0, 6.4, 2.8, 2.4],
        [S_DARK,  -2.6, -1.0, -2.3, 5.2, 1.4, 0.8],
        [S_EYE,   -2.1, -0.7, -2.5, 4.2, 0.7, 0.5],
        [S_EYE,   -0.5, -1.3, -2.4, 1.0, 0.5, 0.5],
        [S_IRON,  -2.4,  0.8, -2.4, 1.0, 0.8, 1.6],
        [S_IRON,   1.4,  0.8, -2.4, 1.0, 0.8, 1.6],
    ]))
    parts.append(joint("core", "body", [0, -0.8, 4.8], [-12, 0, 0], [
        [S_FRAME, -3.4, -2.2, 0.0, 6.8, 4.2, 5.0],
        [S_RUST,  -3.8, -2.8, 0.5, 7.6, 1.6, 4.2],
        [S_CORE,  -2.6, -1.4, 1.2, 5.2, 2.6, 4.0],
        [S_IRON,  -3.2, -1.8, 2.4, 6.4, 0.6, 0.7],
        [S_IRON,  -3.2, -0.2, 3.8, 6.4, 0.6, 0.7],
        [S_EYE,   -0.8, -2.4, 4.6, 1.6, 0.8, 0.6],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"arm_{tag}", "body", [side * 4.4, -0.6, -4.6], [0, side * -12, 0], [
            [S_FRAME, -1.0, -1.0, -4.0, 2.0, 2.0, 4.6],
            [S_IRON,  -0.5, -0.5, -5.2, 1.0, 1.0, 5.4],
            [S_RUST,  -1.4, -2.1, -5.6, 2.8, 1.4, 3.4],
            [S_ORNG,  -1.2, -2.3, -4.8, 2.4, 0.5, 2.0],
        ]))
        parts.append(joint(f"saw_{tag}", f"arm_{tag}", [0, 0.0, -5.6], [0, 0, 0], [
            [S_IRON,  -0.35, -2.6, -2.6, 0.7, 5.2, 5.2],
            [S_IRON,  -0.25, -3.2, -1.1, 0.5, 6.4, 2.2],
            [S_IRON,  -0.25, -1.1, -3.2, 0.5, 2.2, 6.4],
            [S_FRAME, -0.6,  -0.9, -0.9, 1.2, 1.8, 1.8],
            [S_CORE,  -0.7,  -0.4, -0.4, 1.4, 0.8, 0.8],
        ]))
    leg_cfg = [("fl", -1, -2.8, -26), ("fr", 1, -2.8, 26), ("bl", -1, 2.8, 24), ("br", 1, 2.8, -24)]
    for tag, side, zoff, yrot in leg_cfg:
        parts.append(joint(f"leg_{tag}", "body", [side * 4.6, 0.2, zoff], [0, yrot, side * -28], [
            [S_FRAME, 0.0 if side > 0 else -4.6, -1.0, -1.0, 4.6, 2.0, 2.0],
            [S_ARMOR, 0.6 if side > 0 else -4.4, -1.4, -1.2, 3.8, 1.4, 2.4],
            [S_IRON,  1.0 if side > 0 else -3.8,  0.4, -0.5, 2.8, 0.7, 1.0],
        ]))
        parts.append(joint(f"shin_{tag}", f"leg_{tag}", [side * 4.4, 0.0, 0], [0, 0, side * 44], [
            [S_IRON,  -0.7, 0.0, -0.7, 1.4, 8.6, 1.4],
            [S_RUST,  -1.1, 1.2, -1.1, 2.2, 3.6, 2.2],
            [S_FRAME, -0.9, 7.2, -1.2, 1.8, 1.6, 2.4],
        ]))
    return parts


def rig_thunder_mine() -> list[dict]:
    """鸣雷 best_thunder_mine: 0.80 x 0.80 (scale 1.0)."""
    parts = []
    parts.append(joint("body", "root", [0, 18.0, 0], [0, 0, 0], [
        [S_FRAME, -4.4, -4.4, -4.4, 8.8, 8.8, 8.8],
        [S_ARMOR, -4.0, -5.2, -3.8, 8.0, 10.4, 7.6],
        [S_ARMOR, -4.0, -3.8, -5.2, 8.0, 7.6, 10.4],
        [S_RUST,  -4.2, -4.8, -2.6, 8.4, 2.4, 5.2],
        [S_ORNG,  -4.5, -1.2, -5.4, 9.0, 2.4, 10.8],
        [S_CORE,  -2.6, -2.6, -5.5, 5.2, 5.2, 0.6],
        [S_FRAME, -2.8, -0.5, -5.7, 5.6, 1.0, 0.5],
        [S_FRAME, -0.5, -2.8, -5.7, 1.0, 5.6, 0.5],
        [S_CORE,  -2.2, -2.2,  5.0, 4.4, 4.4, 0.6],
        [S_IRON,  -5.6, -1.2, -1.2, 11.2, 2.4, 2.4],
    ]))
    parts.append(joint("beacon", "body", [0, -5.2, 0], [0, 0, 0], [
        [S_FRAME, -2.2, -1.2, -2.2, 4.4, 1.4, 4.4],
        [S_IRON,  -1.8, -2.2, -1.8, 3.6, 1.2, 3.6],
        [S_EYE,   -1.3, -3.4, -1.3, 2.6, 2.0, 2.6],
        [S_IRON,  -2.4, -4.8,  1.2, 0.6, 4.2, 0.6],
        [S_IRON,   1.8, -4.8,  1.2, 0.6, 4.2, 0.6],
        [S_EYE,   -2.5, -5.4,  1.1, 0.8, 0.8, 0.8],
        [S_EYE,    1.7, -5.4,  1.1, 0.8, 0.8, 0.8],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"wheel_{tag}", "body", [side * 5.6, 0, 0], [0, 0, 0], [
            [S_DARK,  -1.4, -5.4, -4.2, 2.8, 10.8, 8.4],
            [S_DARK,  -1.4, -4.2, -5.4, 2.8, 8.4, 10.8],
            [S_DARK,  -1.2, -6.0, -2.2, 2.4, 12.0, 4.4],
            [S_DARK,  -1.2, -2.2, -6.0, 2.4, 4.4, 12.0],
            [S_ARMOR, -1.6, -3.2, -3.2, 3.2, 6.4, 6.4],
            [S_IRON,  -1.8, -1.6, -1.6, 3.6, 3.2, 3.2],
            [S_ORNG,  -1.9, -0.7, -3.4, 3.8, 1.4, 6.8],
        ]))
    for zside, ztag in ((-1, "f"), (1, "b")):
        for xside, xtag in ((-1, "l"), (1, "r")):
            parts.append(joint(f"strut_{ztag}{xtag}", "body", [xside * 3.6, 1.8, zside * 4.2], [zside * -28, 0, xside * 12], [
                [S_IRON, -0.7, -0.6, -0.7, 1.4, 3.6, 1.4],
                [S_RUST, -1.1,  2.2, -1.1, 2.2, 1.1, 2.2],
            ]))
    return parts


def rig_recon_wing() -> list[dict]:
    """巡翼 best_recon_wing: 0.95 x 0.65 (scale 1.0)."""
    parts = []
    parts.append(joint("body", "root", [0, 15.5, 0], [0, 0, 0], [
        [S_ARMOR, -3.2, -2.0, -6.2, 6.4, 3.6, 12.4],
        [S_RUST,  -2.4, -2.8, -5.0, 4.8, 1.4, 9.6],
        [S_ARMOR, -2.2, -1.4, -8.8, 4.4, 2.4, 3.0],
        [S_ORNG,  -2.6, -2.1, -6.8, 5.2, 0.8, 2.0],
        [S_FRAME, -2.6, -1.2,  5.6, 5.2, 2.6, 3.2],
        [S_IRON,  -2.4, -0.8,  8.2, 1.8, 1.8, 1.6],
        [S_IRON,   0.6, -0.8,  8.2, 1.8, 1.8, 1.6],
        [S_CORE,  -2.1, -0.5,  9.4, 1.2, 1.2, 0.8],
        [S_CORE,   0.9, -0.5,  9.4, 1.2, 1.2, 0.8],
        [S_FRAME, -0.5, -5.8,  2.0, 1.0, 3.6, 4.2],
        [S_IRON,  -0.3, -7.2,  4.4, 0.6, 2.8, 0.6],
        [S_EYE,   -0.5, -7.6,  4.2, 1.0, 0.8, 1.0],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"wing_{tag}", "body", [side * 3.0, -1.0, -1.2], [0, side * 18, side * 10], [
            [S_FRAME, 0 if side > 0 else -3.0, -0.8, -2.0, 3.0, 1.4, 4.6],
            [S_ARMOR, 0 if side > 0 else -9.8, -0.6, -1.6, 9.8, 1.0, 5.2],
            [S_RUST,  (2.4 if side > 0 else -7.6), -0.9, -0.6, 5.2, 0.6, 3.6],
            [S_ORNG,  (6.2 if side > 0 else -8.4), -0.8, -1.2, 2.2, 1.2, 4.4],
            [S_IRON,  (1.2 if side > 0 else -5.2),  0.4, -0.8, 4.0, 0.6, 1.0],
        ]))
        parts.append(joint(f"tip_{tag}", f"wing_{tag}", [side * 9.6, -0.2, 0.4], [0, 0, side * -32], [
            [S_ARMOR, -0.6, -2.4, -2.2, 1.2, 4.6, 4.8],
            [S_EYE,   -0.7, -1.2, -2.4, 1.4, 0.8, 1.6],
        ]))
    parts.append(joint("head", "body", [0, 2.2, -3.2], [0, 0, 0], [
        [S_IRON,  -1.0, -0.8, -1.0, 2.0, 1.2, 2.0],
        [S_FRAME, -2.4,  0.2, -2.4, 4.8, 3.4, 4.8],
        [S_DARK,  -1.8,  0.8, -2.8, 3.6, 2.2, 0.8],
        [S_EYE,   -1.2,  1.2, -3.1, 2.4, 1.4, 0.6],
        [S_ORNG,   1.8,  1.2, -2.7, 0.9, 0.9, 1.6],
    ]))
    return parts


def rig_rivet_guard() -> list[dict]:
    """铆骑 best_rivet_guard: 0.95 x 1.95 (scale 1.0)."""
    parts = []
    parts.append(joint("body", "root", [0, 11.5, 0], [0, 0, 0], [
        [S_FRAME, -4.0, -1.5, -2.8, 8.0, 3.4, 5.6],
        [S_ARMOR, -4.6, -1.0, -3.4, 9.2, 2.2, 6.8],
        [S_IRON,  -1.6,  0.8, -3.6, 3.2, 2.2, 2.0],
    ]))
    parts.append(joint("torso", "body", [0, -1.5, 0], [0, 0, 0], [
        [S_FRAME, -4.8, -9.5, -3.2, 9.6, 9.5, 6.4],
        [S_ARMOR, -5.6, -9.8, -4.0, 11.2, 6.8, 8.0],
        [S_RUST,  -4.4, -9.0, -4.6, 8.8, 4.2, 1.4],
        [S_ORNG,  -3.6, -8.2, -4.9, 7.2, 1.2, 0.6],
        [S_CORE,  -1.4, -6.2, -4.8, 2.8, 1.2, 0.6],
        [S_FRAME, -4.2, -9.4,  3.6, 8.4, 8.4, 3.6],
        [S_RUST,  -3.6, -8.8,  6.4, 7.2, 4.6, 1.4],
        [S_IRON,  -3.4, -3.6,  6.2, 2.2, 2.6, 1.4],
        [S_IRON,   1.2, -3.6,  6.2, 2.2, 2.6, 1.4],
    ]))
    parts.append(joint("head", "torso", [0, -10.0, -0.4], [0, 0, 0], [
        [S_ARMOR, -3.6, -6.2, -3.8, 7.2, 6.0, 7.4],
        [S_RUST,  -4.0, -6.8, -4.4, 8.0, 1.8, 8.4],
        [S_DARK,  -3.2, -4.4, -4.3, 6.4, 2.2, 1.0],
        [S_EYE,   -2.8, -3.8, -4.6, 5.6, 1.0, 0.6],
        [S_IRON,  -4.2, -5.0, -1.0, 0.8, 2.4, 2.4],
        [S_IRON,   3.4, -9.4,  1.2, 0.7, 5.6, 0.7],
        [S_EYE,    3.3, -9.8,  1.1, 0.9, 0.6, 0.9],
    ]))
    parts.append(joint("arm_r", "torso", [6.8, -8.2, 0], [-20, 0, -6], [
        [S_RUST,  -2.2, -2.2, -2.8, 4.8, 4.6, 5.6],
        [S_ORNG,  -1.8, -2.4, -2.4, 4.0, 0.8, 4.8],
        [S_FRAME, -1.4,  2.0, -1.4, 2.8, 5.4, 2.8],
        [S_ARMOR, -2.0,  5.6, -8.4, 4.4, 4.2, 11.0],
        [S_RUST,  -1.6,  4.8, -7.4, 3.6, 1.2, 8.0],
        [S_IRON,  -1.0,  6.4, -16.2, 2.0, 2.0, 8.2],
        [S_FRAME, -1.5,  5.9, -16.8, 3.0, 3.0, 1.8],
        [S_CORE,  -1.2,  7.0, -12.4, 2.4, 0.8, 3.0],
        [S_ORNG,  -2.8,  8.6, -6.0, 5.8, 3.8, 3.8],
    ]))
    parts.append(joint("arm_l", "torso", [-6.6, -8.2, 0], [-14, 0, 0], [
        [S_ARMOR, -2.6, -2.2, -2.6, 4.8, 4.2, 5.2],
        [S_FRAME, -1.4,  1.8, -1.4, 2.8, 5.2, 2.8],
        [S_ARMOR, -2.4,  5.8, -4.6, 3.6, 3.8, 6.8],
        [S_IRON,  -2.8,  5.0, -9.2, 1.2, 5.2, 6.2],
        [S_ORNG,  -3.0,  6.4, -8.6, 0.6, 2.4, 4.6],
        [S_IRON,  -1.6,  8.4, -9.4, 1.4, 1.4, 5.2],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"leg_{tag}", "body", [side * 2.8, 0.5, 0], [0, 0, 0], [
            [S_FRAME, -1.6, 0.0, -1.6, 3.2, 5.4, 3.2],
            [S_ARMOR, -2.0, 0.6, -2.2, 4.0, 4.2, 4.2],
            [S_IRON,  -1.2, 4.4, -2.4, 2.4, 2.2, 2.2],
            [S_ARMOR, -2.2, 5.4, -2.2, 4.4, 5.4, 4.8],
            [S_RUST,  -1.8, 6.2, -2.6, 3.6, 3.2, 1.0],
            [S_FRAME, -2.4, 9.8, -3.8, 4.8, 2.2, 6.8],
        ]))
    return parts


def rig_slag_thrower() -> list[dict]:
    """熔渣 best_slag_thrower: 1.15 x 2.05 (scale 1.0)."""
    parts = []
    parts.append(joint("body", "root", [0, 12.0, 0], [0, 0, 0], [
        [S_FRAME, -5.0, -2.0, -3.6, 10.0, 4.0, 7.2],
        [S_ARMOR, -5.6, -1.6, -4.2, 11.2, 3.2, 8.4],
        [S_ORNG,  -4.6, -1.0, -4.5, 9.2, 1.4, 0.8],
    ]))
    parts.append(joint("torso", "body", [0, -1.8, 0], [6, 0, 0], [
        [S_FRAME, -5.8, -11.0, -4.0, 11.6, 11.0, 8.0],
        [S_ARMOR, -6.6, -11.2, -5.0, 13.2, 8.6, 9.4],
        [S_RUST,  -5.4, -10.6, -5.8, 10.8, 5.6, 1.6],
        [S_ORNG,  -6.8, -11.8, -4.4, 13.6, 2.0, 8.4],
        [S_IRON,  -3.2, -5.0, -5.8, 6.4, 3.2, 1.4],
        [S_CORE,  -1.6, -4.2, -6.0, 3.2, 1.4, 0.5],
    ]))
    parts.append(joint("head", "torso", [0, -11.4, -1.4], [-4, 0, 0], [
        [S_ARMOR, -4.2, -5.8, -4.2, 8.4, 5.8, 8.2],
        [S_RUST,  -4.6, -6.4, -4.8, 9.2, 1.8, 9.0],
        [S_DARK,  -3.4, -4.2, -4.7, 6.8, 2.4, 1.0],
        [S_EYE,   -2.8, -3.5, -5.0, 2.2, 1.0, 0.6],
        [S_EYE,    0.6, -3.5, -5.0, 2.2, 1.0, 0.6],
        [S_IRON,  -2.4, -1.6, -5.0, 4.8, 1.4, 1.2],
    ]))
    parts.append(joint("tanks", "torso", [0, -6.4, 4.8], [0, 0, 0], [
        [S_FRAME, -6.2, -5.2, -0.4, 12.4, 10.4, 2.4],
        [S_CORE,  -5.8, -6.2,  1.2, 4.8, 11.4, 4.8],
        [S_IRON,  -6.2, -6.8,  0.8, 5.6, 1.6, 5.6],
        [S_IRON,  -6.2,  4.4,  0.8, 5.6, 1.6, 5.6],
        [S_FRAME, -6.1, -2.4,  0.9, 5.4, 1.0, 5.4],
        [S_FRAME, -6.1,  1.2,  0.9, 5.4, 1.0, 5.4],
        [S_CORE,   1.0, -6.2,  1.2, 4.8, 11.4, 4.8],
        [S_IRON,   0.6, -6.8,  0.8, 5.6, 1.6, 5.6],
        [S_IRON,   0.6,  4.4,  0.8, 5.6, 1.6, 5.6],
        [S_FRAME,  0.7, -2.4,  0.9, 5.4, 1.0, 5.4],
        [S_FRAME,  0.7,  1.2,  0.9, 5.4, 1.0, 5.4],
        [S_ORNG,  -4.2, -8.2,  2.6, 8.4, 1.6, 1.8],
    ]))
    parts.append(joint("arm_r", "torso", [7.8, -9.2, 0], [-16, 0, 0], [
        [S_RUST,  -2.6, -2.6, -3.4, 5.8, 5.6, 6.8],
        [S_ORNG,  -2.2, -2.8, -3.0, 5.0, 0.9, 6.0],
        [S_FRAME, -1.8,  2.4, -1.8, 3.6, 5.6, 3.6],
        [S_ARMOR, -2.4,  6.4, -9.2, 5.0, 4.6, 12.0],
        [S_IRON,  -1.8,  7.0, -15.4, 3.6, 3.4, 6.6],
        [S_FRAME, -2.2,  6.6, -16.8, 4.4, 4.2, 2.0],
        [S_CORE,  -1.4,  7.4, -17.1, 2.8, 2.6, 0.8],
        [S_ORNG,  -1.2, 10.8, -13.0, 2.4, 1.4, 8.0],
        [S_CORE,  -0.6, 11.0, -15.6, 1.2, 1.0, 1.6],
    ]))
    parts.append(joint("arm_l", "torso", [-7.8, -9.2, 0], [-18, 0, 0], [
        [S_ARMOR, -3.2, -2.6, -3.4, 5.8, 5.4, 6.8],
        [S_FRAME, -1.8,  2.4, -1.8, 3.6, 5.6, 3.6],
        [S_ARMOR, -2.4,  6.4, -4.8, 4.4, 4.4, 7.0],
        [S_RUST,  -3.4,  5.0, -7.8, 1.6, 7.6, 7.8],
        [S_ORNG,  -3.6,  7.6, -7.2, 0.6, 1.8, 6.4],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"leg_{tag}", "body", [side * 3.4, 0.4, 0], [0, 0, 0], [
            [S_FRAME, -2.0, 0.0, -2.0, 4.0, 5.2, 4.0],
            [S_ARMOR, -2.5, 0.4, -2.6, 5.0, 4.4, 5.2],
            [S_ARMOR, -2.8, 4.8, -3.0, 5.6, 5.4, 5.8],
            [S_RUST,  -2.2, 5.4, -3.5, 4.4, 3.8, 1.2],
            [S_FRAME, -3.0, 9.2, -4.4, 6.0, 2.4, 7.8],
        ]))
    return parts


def rig_skylancer() -> list[dict]:
    """猎空 best_skylancer: 1.20 x 2.15 (scale 1.0)."""
    parts = []
    parts.append(joint("body", "root", [0, 10.0, 0], [0, 0, 0], [
        [S_FRAME, -5.6, -1.6, -4.2, 11.2, 3.4, 8.4],
        [S_ARMOR, -6.2, -2.2, -4.8, 12.4, 2.2, 9.6],
        [S_IRON,  -4.2, -3.2, -4.2, 8.4, 1.4, 8.4],
    ]))
    parts.append(joint("turret", "body", [0, -3.2, 0], [0, 0, 0], [
        [S_ARMOR, -5.6, -7.8, -5.4, 11.2, 7.8, 11.4],
        [S_RUST,  -4.8, -8.4, -4.8, 9.6, 1.8, 9.6],
        [S_ORNG,  -5.8, -4.4, -5.8, 11.6, 1.4, 2.4],
        [S_DARK,  -3.2, -6.6, -6.0, 6.4, 2.8, 1.2],
        [S_EYE,   -2.6, -5.8, -6.3, 5.2, 1.2, 0.6],
        [S_FRAME, -4.4, -6.8,  5.6, 8.8, 6.2, 3.2],
        [S_CORE,  -2.4, -5.2,  8.4, 4.8, 2.4, 0.8],
    ]))
    parts.append(joint("guns", "turret", [0, -5.0, -3.4], [-22, 0, 0], [
        [S_FRAME, -7.2, -2.0, -3.0, 14.4, 4.0, 5.2],
        [S_ARMOR, -8.8, -2.4, -5.2, 3.4, 4.4, 8.6],
        [S_ARMOR,  5.4, -2.4, -5.2, 3.4, 4.4, 8.6],
        [S_IRON,  -8.0, -1.2, -18.2, 1.8, 1.8, 13.6],
        [S_IRON,   6.2, -1.2, -18.2, 1.8, 1.8, 13.6],
        [S_FRAME, -8.4, -1.6, -12.6, 2.6, 2.6, 3.8],
        [S_FRAME,  5.8, -1.6, -12.6, 2.6, 2.6, 3.8],
        [S_ORNG,  -8.5, -1.7, -19.2, 2.8, 2.8, 1.6],
        [S_ORNG,   5.7, -1.7, -19.2, 2.8, 2.8, 1.6],
    ]))
    parts.append(joint("pod", "turret", [-7.2, -8.4, 0.8], [-16, 0, 0], [
        [S_RUST,  -2.8, -3.4, -4.4, 5.6, 6.4, 9.2],
        [S_FRAME, -2.4, -2.8, -4.8, 4.8, 5.2, 1.0],
        [S_EYE,   -1.8, -2.2, -5.2, 1.4, 1.4, 0.9],
        [S_EYE,    0.4, -2.2, -5.2, 1.4, 1.4, 0.9],
        [S_EYE,   -1.8,  0.2, -5.2, 1.4, 1.4, 0.9],
        [S_EYE,    0.4,  0.2, -5.2, 1.4, 1.4, 0.9],
        [S_ORNG,  -3.1, -1.0, -3.0, 0.6, 2.0, 6.2],
    ]))
    parts.append(joint("radar", "turret", [1.6, -8.8, 2.2], [0, 0, 0], [
        [S_IRON,  -1.0, -3.2, -1.0, 2.0, 3.4, 2.0],
        [S_FRAME, -5.8, -6.2, -0.8, 11.6, 3.2, 1.6],
        [S_IRON,  -5.4, -5.8, -1.2, 10.8, 0.8, 0.8],
        [S_IRON,  -5.4, -4.2, -1.2, 10.8, 0.8, 0.8],
        [S_ORNG,  -6.2, -6.6, -1.2, 1.2, 4.0, 2.4],
        [S_ORNG,   5.0, -6.6, -1.2, 1.2, 4.0, 2.4],
        [S_EYE,   -0.6, -7.0, -0.6, 1.2, 1.0, 1.2],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"leg_{tag}", "body", [side * 4.8, 0.6, 0], [0, 0, 0], [
            [S_FRAME, -1.6,  0.0, -1.8, 3.2, 5.4, 3.6],
            [S_ARMOR, -2.2,  0.4, -2.4, 4.4, 4.4, 4.6],
            [S_IRON,  -1.4,  4.4,  0.4, 2.8, 2.6, 2.6],
            [S_ARMOR, -2.2,  5.8, -1.6, 4.4, 5.8, 4.4],
            [S_RUST,  -1.8,  6.4, -2.1, 3.6, 3.8, 1.0],
            [S_FRAME, -2.8, 11.0, -5.2, 5.6, 2.4, 9.6],
            [S_ORNG,  -2.4, 10.8, -5.6, 4.8, 1.2, 2.2],
        ]))
    return parts


def rig_bastion() -> list[dict]:
    """铁壁 best_bastion: 1.75 x 2.55 (scale 1.15)."""
    parts = []
    parts.append(joint("body", "root", [0, 10.5, 0], [0, 0, 0], [
        [S_FRAME, -6.2, -2.0, -4.4, 12.4, 4.2, 8.8],
        [S_ARMOR, -7.0, -1.8, -5.0, 14.0, 3.2, 9.6],
        [S_RUST,  -3.0,  0.6, -5.4, 6.0, 3.0, 2.2],
    ]))
    parts.append(joint("torso", "body", [0, -2.0, 0], [4, 0, 0], [
        [S_FRAME, -7.4, -13.0, -5.2, 14.8, 13.0, 10.4],
        [S_ARMOR, -8.4, -13.6, -6.2, 16.8, 10.4, 11.4],
        [S_RUST,  -7.2, -13.2, -6.8, 14.4, 6.2, 1.6],
        [S_ORNG,  -8.6, -14.2, -5.4, 17.2, 1.8, 9.6],
        [S_FRAME, -6.4, -12.0,  5.2, 12.8, 11.0, 2.8],
        [S_CORE,  -3.6, -9.8,   6.8, 7.2, 6.8, 2.2],
        [S_IRON,  -5.8, -11.2,  7.0, 1.6, 9.6, 1.6],
        [S_IRON,   4.2, -11.2,  7.0, 1.6, 9.6, 1.6],
        [S_IRON,  -2.6, -10.8,  8.4, 5.2, 1.2, 1.2],
        [S_ORNG,  -5.6, -4.4,   7.4, 11.2, 1.6, 1.8],
    ]))
    parts.append(joint("head", "torso", [0, -13.6, -1.6], [0, 0, 0], [
        [S_ARMOR, -4.6, -5.8, -4.6, 9.2, 5.8, 9.2],
        [S_RUST,  -5.2, -6.6, -5.2, 10.4, 2.0, 10.2],
        [S_DARK,  -3.8, -4.0, -5.1, 7.6, 2.2, 1.0],
        [S_EYE,   -3.2, -3.4, -5.4, 6.4, 1.0, 0.6],
    ]))
    parts.append(joint("arm_l", "torso", [-9.6, -10.6, -1.2], [-10, 16, 0], [
        [S_RUST,  -3.8, -3.4, -4.2, 6.6, 6.8, 8.4],
        [S_ORNG,  -3.4, -3.8, -3.6, 5.8, 1.0, 7.2],
        [S_FRAME, -2.2,  2.8, -2.2, 4.4, 6.8, 4.4],
        [S_IRON,  -2.6,  8.2, -5.4, 5.2, 4.2, 6.4],
    ]))
    parts.append(joint("shield", "arm_l", [7.6, 6.8, -9.2], [0, -16, 0], [
        [S_FRAME, -9.6, -14.6, -1.4, 19.2, 28.4, 2.4],
        [S_ARMOR, -10.2, -15.2, -2.4, 20.4, 29.0, 1.8],
        [S_RUST,  -8.8, -13.8, -3.0, 17.6, 8.6, 1.2],
        [S_RUST,  -8.8,   4.4, -3.0, 17.6, 8.8, 1.2],
        [S_ORNG,  -9.8,  -3.2, -3.2, 19.6, 4.6, 1.0],
        [S_DARK,  -4.6, -10.8, -3.4, 9.2, 2.2, 0.8],
        [S_EYE,   -3.4, -10.1, -3.6, 6.8, 0.8, 0.6],
        [S_IRON,  -10.8, -12.0, -2.6, 1.4, 24.0, 2.4],
        [S_IRON,    9.4, -12.0, -2.6, 1.4, 24.0, 2.4],
        [S_IRON,   -8.6,  13.2, -3.0, 4.4, 2.4, 2.2],
        [S_IRON,    4.2,  13.2, -3.0, 4.4, 2.4, 2.2],
    ]))
    parts.append(joint("arm_r", "torso", [9.6, -10.6, 0], [-14, 0, 0], [
        [S_ARMOR, -2.8, -3.4, -4.2, 6.6, 6.8, 8.4],
        [S_RUST,  -2.4, -3.8, -3.6, 5.8, 1.2, 7.2],
        [S_FRAME, -2.2,  2.8, -2.2, 4.4, 7.2, 4.4],
        [S_ARMOR, -2.8,  8.6, -4.4, 5.6, 5.4, 7.4],
        [S_IRON,  -2.0, 10.0, -8.2, 4.0, 3.2, 4.4],
        [S_ORNG,  -2.4,  9.2, -5.0, 4.8, 1.2, 5.6],
    ]))
    parts.append(joint("pistons", "torso", [0, -6.5, 7.6], [0, 0, 0], [
        [S_IRON, -4.6, -3.2, -0.6, 1.2, 6.4, 1.2],
        [S_IRON,  3.4, -3.2, -0.6, 1.2, 6.4, 1.2],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"leg_{tag}", "body", [side * 4.4, 0.5, 0], [0, 0, 0], [
            [S_FRAME, -2.4,  0.0, -2.4, 4.8, 5.8, 4.8],
            [S_ARMOR, -3.2,  0.4, -3.2, 6.4, 5.0, 6.4],
            [S_ARMOR, -3.4,  5.2, -3.6, 6.8, 6.2, 7.2],
            [S_RUST,  -2.8,  5.8, -4.2, 5.6, 4.2, 1.4],
            [S_IRON,  -1.8,  4.4,  2.4, 3.6, 5.4, 2.0],
            [S_FRAME, -3.8, 10.2, -5.4, 7.6, 2.8, 9.6],
        ]))
    return parts


def rig_borer() -> list[dict]:
    """凿岩 best_borer: 1.85 x 2.65 (scale 1.18)."""
    parts = []
    parts.append(joint("body", "root", [0, 10.5, 1.0], [0, 0, 0], [
        [S_FRAME, -6.4, -2.0, -4.4, 12.8, 4.2, 8.8],
        [S_ARMOR, -7.0, -1.6, -5.0, 14.0, 3.0, 9.6],
    ]))
    parts.append(joint("torso", "body", [0, -2.0, 0], [14, 0, 0], [
        [S_FRAME, -7.2, -12.6, -5.0, 14.4, 12.6, 10.4],
        [S_ARMOR, -8.4, -13.2, -6.4, 16.8, 10.0, 12.0],
        [S_ORNG,  -7.6, -13.8, -6.8, 15.2, 3.4, 10.4],
        [S_RUST,  -6.4, -9.8,  -7.2, 12.8, 6.2, 2.0],
        [S_IRON,  -4.6, -5.2,  -7.6, 9.2, 2.8, 1.6],
        [S_CORE,  -2.2, -4.6,  -7.8, 4.4, 1.4, 0.6],
        [S_ARMOR, -7.6, -12.2,  4.8, 5.6, 8.6, 5.4],
        [S_ARMOR,  2.0, -12.2,  4.8, 5.6, 8.6, 5.4],
        [S_IRON,  -6.8, -10.8,  9.6, 4.0, 4.4, 2.2],
        [S_IRON,   2.8, -10.8,  9.6, 4.0, 4.4, 2.2],
        [S_CORE,  -6.2, -10.2, 11.4, 2.8, 3.2, 0.9],
        [S_CORE,   3.4, -10.2, 11.4, 2.8, 3.2, 0.9],
    ]))
    parts.append(joint("head", "torso", [0, -11.4, -6.2], [-12, 0, 0], [
        [S_ARMOR, -4.4, -4.4, -3.4, 8.8, 5.2, 5.6],
        [S_DARK,  -3.6, -3.2, -3.8, 7.2, 2.2, 0.9],
        [S_EYE,   -3.0, -2.6, -4.1, 6.0, 1.0, 0.6],
        [S_RUST,  -4.8, -5.2, -3.8, 9.6, 1.6, 6.0],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"arm_{tag}", "torso", [side * 9.8, -9.4, -1.0], [-22, 0, side * 4], [
            [S_RUST,  -3.6, -3.6, -4.4, 7.2, 7.0, 8.8],
            [S_ORNG,  -3.2, -4.0, -3.8, 6.4, 1.0, 7.6],
            [S_FRAME, -2.4,  2.6, -2.4, 4.8, 6.0, 4.8],
            [S_ARMOR, -3.4,  6.4, -7.8, 6.8, 6.4, 10.6],
            [S_ORNG,  -3.8,  5.8, -8.2, 7.6, 2.2, 8.8],
            [S_IRON,  -3.6,  8.8, -6.0, 7.2, 1.4, 6.4],
        ]))
        parts.append(joint(f"drill_{tag}", f"arm_{tag}", [0, 9.6, -8.2], [0, 0, 0], [
            [S_IRON,  -3.0, -3.0, -3.2, 6.0, 6.0, 3.6],
            [S_RUST,  -3.3, -1.0, -2.8, 6.6, 2.0, 2.2],
            [S_IRON,  -2.3, -2.3, -6.4, 4.6, 4.6, 3.6],
            [S_ORNG,  -1.0, -2.6, -5.8, 2.0, 5.2, 2.2],
            [S_IRON,  -1.6, -1.6, -9.4, 3.2, 3.2, 3.4],
            [S_IRON,  -0.9, -0.9, -12.0, 1.8, 1.8, 2.8],
            [S_CORE,  -0.5, -0.5, -12.8, 1.0, 1.0, 1.0],
        ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"leg_{tag}", "body", [side * 4.6, 0.5, 0], [0, 0, 0], [
            [S_FRAME, -2.4,  0.0, -2.4, 4.8, 5.8, 4.8],
            [S_ARMOR, -3.2,  0.4, -3.0, 6.4, 4.8, 6.0],
            [S_ARMOR, -3.4,  5.0, -3.2, 6.8, 6.4, 7.0],
            [S_RUST,  -2.8,  5.6, -3.8, 5.6, 4.0, 1.4],
            [S_FRAME, -3.8, 10.2, -5.6, 7.6, 2.8, 10.2],
            [S_IRON,  -3.2, 11.2, -6.6, 2.2, 1.6, 1.6],
            [S_IRON,   1.0, 11.2, -6.6, 2.2, 1.6, 1.6],
        ]))
    return parts


def rig_siege_carrier() -> list[dict]:
    """山轰 best_siege_carrier: 2.10 x 1.85 (scale 1.15)."""
    parts = []
    parts.append(joint("body", "root", [0, 17.5, 0], [0, 0, 0], [
        [S_FRAME, -8.8, -3.4, -12.4, 17.6, 6.2, 24.8],
        [S_ARMOR, -9.4, -4.4, -13.2, 18.8, 3.8, 25.6],
        [S_RUST,  -8.2, -4.0, -15.0, 16.4, 3.4, 3.2],
        [S_ORNG,  -7.4, -4.4, -15.4, 14.8, 1.0, 1.2],
        [S_DARK,  -3.2, -3.4, -15.6, 6.4, 1.6, 0.8],
        [S_EYE,   -2.4, -3.0, -15.9, 4.8, 0.8, 0.5],
        [S_IRON,  -7.2, -5.2, -7.2, 14.4, 1.2, 14.4],
        [S_FRAME,  9.2, -4.0, -5.0, 3.0, 4.0, 10.4],
        [S_ORNG,   9.8, -3.4, -4.0, 1.8, 1.6, 2.4],
        [S_ORNG,   9.8, -3.4, -0.8, 1.8, 1.6, 2.4],
        [S_ORNG,   9.8, -3.4,  2.4, 1.8, 1.6, 2.4],
        [S_CORE,  -5.6, -2.6, 12.2, 11.2, 2.2, 0.8],
        [S_IRON,  -6.2, -3.0, 12.8, 12.4, 0.7, 0.6],
        [S_IRON,  -6.2, -1.4, 12.8, 12.4, 0.7, 0.6],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"track_{tag}", "body", [side * 11.2, 1.5, 0], [0, 0, 0], [
            [S_DARK,  -2.8, -2.4, -14.0, 5.6, 7.4, 28.0],
            [S_ARMOR, -3.2, -3.2, -13.6, 6.4, 3.2, 27.2],
            [S_RUST,  -3.4, -2.4, -10.8, 6.8, 1.8, 21.6],
            [S_IRON,  -3.0,  1.2, -11.4, 6.0, 3.2, 3.2],
            [S_IRON,  -3.0,  1.2,  -4.2, 6.0, 3.2, 3.2],
            [S_IRON,  -3.0,  1.2,   3.0, 6.0, 3.2, 3.2],
            [S_IRON,  -3.0,  1.2,  10.2, 6.0, 3.2, 3.2],
        ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"spade_{tag}", "body", [side * 6.4, 0.6, 12.4], [28, 0, 0], [
            [S_IRON, -1.2, -1.2, 0.0, 2.4, 2.4, 6.6],
            [S_RUST, -2.8, -0.4, 5.4, 5.6, 5.6, 1.8],
            [S_ORNG, -2.4,  3.8, 5.2, 4.8, 1.2, 2.2],
        ]))
    parts.append(joint("turret", "body", [0, -5.2, 0.4], [0, 0, 0], [
        [S_FRAME, -6.8, -6.2, -6.4, 13.6, 6.2, 13.6],
        [S_ARMOR, -7.8, -7.4, -7.2, 15.6, 6.8, 14.8],
        [S_RUST,  -8.4, -8.2, -6.0, 2.0, 7.6, 12.8],
        [S_RUST,   6.4, -8.2, -6.0, 2.0, 7.6, 12.8],
        [S_ORNG,  -6.4, -7.8,  5.6, 12.8, 2.0, 3.6],
        [S_EYE,    4.4, -9.2, -4.8, 2.4, 2.0, 2.8],
        [S_IRON,  -5.6, -12.6, 4.8, 0.7, 5.6, 0.7],
    ]))
    parts.append(joint("barrel", "turret", [0, -5.0, -3.6], [-32, 0, 0], [
        [S_ARMOR, -3.6, -3.4, -6.8, 7.2, 6.6, 11.4],
        [S_IRON,  -2.4, -2.4, -22.6, 4.8, 4.8, 16.8],
        [S_RUST,  -3.0, -3.0, -13.4, 6.0, 6.0, 5.4],
        [S_IRON,  -3.4,  1.6, -14.8, 1.8, 1.8, 9.8],
        [S_IRON,   1.6,  1.6, -14.8, 1.8, 1.8, 9.8],
        [S_FRAME, -3.2, -3.2, -25.2, 6.4, 6.4, 3.2],
        [S_ORNG,  -3.4, -3.4, -23.8, 6.8, 1.4, 1.4],
        [S_CORE,  -1.8, -1.8, -25.4, 3.6, 3.6, 0.6],
    ]))
    return parts


def rig_deluge() -> list[dict]:
    """决堤 best_deluge: 3.40 x 5.80 (scale 1.75)."""
    parts = []
    parts.append(joint("body", "root", [0, -1.31, 0], [0, 0, 0], [
        [S_FRAME, -6.8, -3.0, -4.4, 13.6, 5.6, 8.8],
        [S_ARMOR, -7.6, -2.4, -5.2, 15.2, 3.8, 10.4],
        [S_RUST,  -3.2,  0.4, -5.8, 6.4, 4.2, 3.0],
        [S_ORNG,  -2.4,  1.4, -6.1, 4.8, 1.0, 0.8],
        [S_IRON,  -7.8, -0.6, -1.6, 15.6, 2.4, 3.2],
    ]))
    parts.append(joint("hull", "body", [0, -3.0, 0], [0, 0, 0], [
        [S_FRAME, -8.2, -13.6, -5.2, 16.4, 13.6, 10.6],
        [S_ARMOR, -9.2, -13.8, -5.8, 18.4, 9.6, 11.4],
        [S_ARMOR, -6.4, -4.8,  -4.6, 12.8, 4.8, 9.2],
        [S_IRON,  -7.2, -5.6,  -5.0, 2.0, 4.8, 2.0],
        [S_IRON,   5.2, -5.6,  -5.0, 2.0, 4.8, 2.0],
        [S_ORNG,  -8.4, -14.4, -5.4, 16.8, 1.4, 9.8],
        [S_FRAME, -7.2, -12.8,  5.2, 14.4, 11.8, 3.8],
        [S_RUST,  -6.6, -12.0,  8.4, 5.2, 8.4, 1.6],
        [S_RUST,   1.4, -12.0,  8.4, 5.2, 8.4, 1.6],
        [S_CORE,  -5.6, -10.8,  9.6, 3.2, 6.0, 0.7],
        [S_CORE,   2.4, -10.8,  9.6, 3.2, 6.0, 0.7],
    ]))
    parts.append(joint("core", "hull", [0, -8.8, -6.0], [0, 0, 45], [
        [S_FRAME, -3.2, -3.2, -0.8, 6.4, 6.4, 1.6],
        [S_IRON,  -2.6, -2.6, -1.2, 5.2, 5.2, 1.0],
        [S_CORE,  -2.0, -2.0, -1.6, 4.0, 4.0, 1.0],
        [S_EYE,   -1.0, -1.0, -1.9, 2.0, 2.0, 0.6],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"armor_chest_{tag}", "hull", [side * 5.8, -9.0, -6.2], [8, side * -12, 0], [
            [S_RUST, -3.2, -4.0, -1.2, 6.4, 8.0, 2.2],
            [S_ORNG, -2.6, -3.2, -1.6, 5.2, 1.6, 0.8],
            [S_IRON, -2.8,  2.2, -1.5, 5.6, 1.2, 0.8],
        ]))
    parts.append(joint("head", "hull", [0, -14.2, -1.4], [0, 0, 0], [
        [S_ARMOR, -4.6, -4.8, -4.4, 9.2, 4.8, 8.6],
        [S_RUST,  -5.2, -5.6, -5.0, 10.4, 1.8, 9.6],
        [S_DARK,  -4.0, -3.4, -4.8, 8.0, 2.0, 1.0],
        [S_EYE,   -3.6, -2.8, -5.1, 7.2, 0.9, 0.6],
        [S_IRON,  -5.4, -7.8,  0.4, 0.8, 4.4, 1.2],
        [S_IRON,   4.6, -7.8,  0.4, 0.8, 4.4, 1.2],
        [S_EYE,   -0.8, -6.2, -4.6, 1.6, 0.8, 0.8],
    ]))
    parts.append(joint("command_array", "hull", [0, -14.0, 6.4], [-10, 0, 0], [
        [S_FRAME, -5.2, -4.4, -1.4, 10.4, 5.4, 3.2],
        [S_ARMOR, -4.6, -5.0, -1.0, 9.2, 2.2, 2.6],
        [S_IRON,  -5.8, -11.4, -0.6, 1.4, 10.0, 1.8],
        [S_IRON,   4.4, -11.4, -0.6, 1.4, 10.0, 1.8],
        [S_ORNG,  -6.2, -10.0, -1.0, 2.2, 2.2, 2.6],
        [S_ORNG,   4.0, -10.0, -1.0, 2.2, 2.2, 2.6],
        [S_ARMOR, -2.6, -9.2,  0.2, 5.2, 4.4, 1.2],
        [S_EYE,   -1.4, -8.2, -0.4, 2.8, 2.4, 0.8],
        [S_IRON,  -0.4, -14.2, 0.4, 0.8, 5.4, 0.8],
        [S_EYE,   -0.7, -14.8, 0.1, 1.4, 1.0, 1.4],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"pod_{tag}", "hull", [side * 9.6, -14.6, 1.0], [-10, 0, side * 6], [
            [S_ARMOR, -3.4, -4.4, -4.2, 6.8, 5.6, 8.6],
            [S_RUST,  -3.6, -5.0, -3.6, 7.2, 1.2, 7.4],
            [S_FRAME, -3.0, -3.8, -4.6, 6.0, 4.4, 0.8],
            [S_EYE,   -2.4, -3.2, -5.0, 1.2, 1.2, 0.7],
            [S_EYE,   -0.6, -3.2, -5.0, 1.2, 1.2, 0.7],
            [S_EYE,    1.2, -3.2, -5.0, 1.2, 1.2, 0.7],
            [S_ORNG,  -2.4, -1.2, -5.0, 1.2, 1.2, 0.7],
            [S_ORNG,  -0.6, -1.2, -5.0, 1.2, 1.2, 0.7],
            [S_ORNG,   1.2, -1.2, -5.0, 1.2, 1.2, 0.7],
        ]))
    parts.append(joint("arm_l", "hull", [-11.8, -10.8, 0], [-12, 0, 6], [
        [S_FRAME, -3.0, -3.0, -3.2, 6.0, 9.6, 6.4],
        [S_ARMOR, -3.8, -3.8, -4.2, 7.6, 6.8, 8.4],
        [S_RUST,  -4.4, -4.4, -4.0, 8.2, 2.2, 8.0],
        [S_ORNG,  -4.6, -1.8, -3.6, 1.2, 4.4, 7.2],
        [S_ARMOR, -3.4,  6.2, -7.8, 6.8, 6.2, 11.4],
        [S_RUST,  -4.6,  7.4, -3.8, 2.4, 5.2, 6.4],
        [S_ORNG,  -3.6,  6.0, -7.2, 7.2, 1.2, 8.6],
    ]))
    parts.append(joint("minigun", "arm_l", [0, 9.4, -8.2], [0, 0, 0], [
        [S_IRON,  -2.0, -2.0, -12.4, 1.4, 1.4, 12.8],
        [S_IRON,   0.6, -2.0, -12.4, 1.4, 1.4, 12.8],
        [S_IRON,  -2.0,  0.6, -12.4, 1.4, 1.4, 12.8],
        [S_IRON,   0.6,  0.6, -12.4, 1.4, 1.4, 12.8],
        [S_FRAME, -2.5, -2.5,  -4.8, 5.0, 5.0, 1.8],
        [S_FRAME, -2.5, -2.5, -10.4, 5.0, 5.0, 1.8],
        [S_CORE,  -0.7, -0.7, -11.6, 1.4, 1.4, 8.0],
    ]))
    parts.append(joint("arm_r", "hull", [11.8, -10.8, 0], [-14, 0, -6], [
        [S_FRAME, -3.0, -3.0, -3.2, 6.0, 9.6, 6.4],
        [S_ARMOR, -3.8, -3.8, -4.2, 7.6, 6.8, 8.4],
        [S_RUST,  -3.8, -4.4, -4.0, 8.2, 2.2, 8.0],
        [S_ORNG,   3.4, -1.8, -3.6, 1.2, 4.4, 7.2],
        [S_ARMOR, -3.2,  5.8, -9.8, 6.4, 6.4, 13.8],
        [S_IRON,  -3.0,  6.0, -24.4, 1.8, 5.4, 15.6],
        [S_IRON,   1.2,  6.0, -24.4, 1.8, 5.4, 15.6],
        [S_CORE,  -1.2,  7.4, -23.6, 2.4, 2.6, 14.4],
        [S_RUST,  -3.6,  5.4, -14.8, 7.2, 1.6, 4.2],
        [S_RUST,  -3.6,  5.4, -20.6, 7.2, 1.6, 3.6],
        [S_ORNG,  -3.4, 11.2, -19.2, 6.8, 1.4, 9.2],
        [S_EYE,   -1.0,  7.8, -24.8, 2.0, 1.8, 0.8],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"thigh_{tag}", "body", [side * 5.6, 1.5, 0], [-14, 0, side * 4], [
            [S_FRAME, -2.8, -1.5, -2.8, 5.6, 11.5, 5.6],
            [S_ARMOR, -3.6,  0.5, -3.8, 7.2, 7.6, 6.6],
            [S_RUST,  -3.0,  1.2, -4.4, 6.0, 5.4, 1.4],
            [S_IRON,  side * 2.4 - 0.8, 2.0, -1.6, 1.6, 7.0, 3.2],
        ]))
        parts.append(joint(f"shin_{tag}", f"thigh_{tag}", [0, 10.0, -1.0], [28, 0, 0], [
            [S_FRAME, -2.6, -1.5, -2.4, 5.2, 12.5, 5.2],
            [S_ARMOR, -3.4,  2.2, -3.8, 6.8, 8.6, 5.8],
            [S_ORNG,  -3.0, -1.2, -3.8, 6.0, 3.0, 2.2],
            [S_RUST,  -2.6,  3.8, -4.4, 5.2, 5.2, 1.4],
            [S_IRON,  -1.8,  2.0,  2.2, 3.6, 8.6, 2.0],
        ]))
        parts.append(joint(f"foot_{tag}", f"shin_{tag}", [0, 11.5, 1.0], [-14, 0, 0], [
            [S_FRAME, -3.4, -1.0, -3.4, 6.8, 4.0, 7.2],
            [S_ARMOR, -4.2,  0.6, -5.6, 8.4, 2.6, 10.8],
            [S_IRON,  -4.0,  1.2, -8.0, 3.2, 2.0, 3.8],
            [S_IRON,   0.8,  1.2, -8.0, 3.2, 2.0, 3.8],
            [S_RUST,  -2.8,  1.0,  4.0, 5.6, 2.0, 3.6],
        ]))
    return parts


UNITS: list[dict] = [
    {"id": "best_saw_spider",    "zh": "锯蛛", "en": "Saw Spider",    "scale": 1.00, "w": 0.90, "h": 0.65, "rig": rig_saw_spider,    "cam": (-36, 24), "tier": 1},
    {"id": "best_thunder_mine",  "zh": "鸣雷", "en": "Thunder Mine",  "scale": 1.00, "w": 0.80, "h": 0.80, "rig": rig_thunder_mine,  "cam": (-34, 22), "tier": 1},
    {"id": "best_recon_wing",    "zh": "巡翼", "en": "Recon Wing",    "scale": 1.00, "w": 0.95, "h": 0.65, "rig": rig_recon_wing,    "cam": (-34, 24), "tier": 1},
    {"id": "best_rivet_guard",   "zh": "铆骑", "en": "Rivet Guard",   "scale": 1.00, "w": 0.95, "h": 1.95, "rig": rig_rivet_guard,   "cam": (42,  14), "tier": 2},
    {"id": "best_slag_thrower",  "zh": "熔渣", "en": "Slag Thrower",  "scale": 1.00, "w": 1.15, "h": 2.05, "rig": rig_slag_thrower,  "cam": (44,  15), "tier": 2},
    {"id": "best_skylancer",     "zh": "猎空", "en": "Skylancer",     "scale": 1.00, "w": 1.20, "h": 2.15, "rig": rig_skylancer,     "cam": (48,  16), "tier": 2},
    {"id": "best_bastion",       "zh": "铁壁", "en": "Bastion",       "scale": 1.15, "w": 1.75, "h": 2.55, "rig": rig_bastion,       "cam": (-34, 15), "tier": 3},
    {"id": "best_borer",         "zh": "凿岩", "en": "Borer",         "scale": 1.18, "w": 1.85, "h": 2.65, "rig": rig_borer,         "cam": (-34, 18), "tier": 3},
    {"id": "best_siege_carrier", "zh": "山轰", "en": "Siege Carrier", "scale": 1.15, "w": 2.10, "h": 1.85, "rig": rig_siege_carrier, "cam": (48,  20), "tier": 3},
    {"id": "best_deluge",        "zh": "决堤", "en": "Deluge",        "scale": 1.75, "w": 3.40, "h": 5.80, "rig": rig_deluge,        "cam": (32,  14), "tier": 4},
]


# ---------------------------------------------------------------------------
# 3. True Per-Pixel Z-Buffered 3D Orthographic Rasterizer
# ---------------------------------------------------------------------------

def mat_mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(4)) for j in range(4)] for i in range(4)]

def mat_vec(m, v):
    return (
        m[0][0]*v[0] + m[0][1]*v[1] + m[0][2]*v[2] + m[0][3],
        m[1][0]*v[0] + m[1][1]*v[1] + m[1][2]*v[2] + m[1][3],
        m[2][0]*v[0] + m[2][1]*v[1] + m[2][2]*v[2] + m[2][3],
    )

def mat_translate(x, y, z):
    return [[1,0,0,x],[0,1,0,y],[0,0,1,z],[0,0,0,1]]

def mat_rx(deg):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return [[1,0,0,0],[0,c,-s,0],[0,s,c,0],[0,0,0,1]]

def mat_ry(deg):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return [[c,0,s,0],[0,1,0,0],[-s,0,c,0],[0,0,0,1]]

def mat_rz(deg):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return [[c,-s,0,0],[s,c,0,0],[0,0,1,0],[0,0,0,1]]

STRIPE_RGB = [
    (78, 86, 94),     # 0 dark slate grey armor
    (176, 184, 190),  # 1 worn old iron / bare steel
    (44, 48, 56),     # 2 charcoal frame
    (166, 62, 50),    # 3 rust-red armor
    (226, 126, 42),   # 4 dark-orange warning accent
    (255, 136, 36),   # 5 glowing molten orange core (emissive)
    (34, 38, 46),     # 6 dark visor / treads
    (255, 48, 44),    # 7 glowing crimson scanner eye (emissive)
]
EMISSIVE = {5, 7}

CUBE_FACES = [
    (0, 1, 2, 3),  # front (-Z)
    (5, 4, 7, 6),  # back (+Z)
    (4, 0, 3, 7),  # left (-X)
    (1, 5, 6, 2),  # right (+X)
    (4, 5, 1, 0),  # top (-Y)
    (3, 2, 6, 7),  # bottom (+Y)
]


def collect_world_faces(rig: list[dict]) -> tuple[list[tuple], tuple[float, float, float, float, float, float]]:
    mats = {"root": [[1,0,0,0],[0,1,0,0],[0,0,1,0],[0,0,0,1]]}
    for j in rig:
        px, py, pz = j["pivot"]
        rx, ry, rz = j["rotation"]
        local = mat_mul(mat_translate(px, py, pz), mat_mul(mat_rz(rz), mat_mul(mat_ry(ry), mat_rx(rx))))
        mats[j["name"]] = mat_mul(mats[j["parent"]], local)

    faces = []
    xs, ys, zs = [], [], []
    for j in rig:
        m = mats[j["name"]]
        for box in j["boxes"]:
            st, x, y, z, w, h, d = box
            verts_local = [
                (x,     y,     z),
                (x + w, y,     z),
                (x + w, y + h, z),
                (x,     y + h, z),
                (x,     y,     z + d),
                (x + w, y,     z + d),
                (x + w, y + h, z + d),
                (x,     y + h, z + d),
            ]
            verts = []
            for v in verts_local:
                wx, wy, wz = mat_vec(m, v)
                vx, vy, vz = -wx, 24.0 - wy, -wz
                verts.append((vx, vy, vz))
                xs.append(vx); ys.append(vy); zs.append(vz)

            cx = sum(p[0] for p in verts) * 0.125
            cy = sum(p[1] for p in verts) * 0.125
            cz = sum(p[2] for p in verts) * 0.125
            for idxs in CUBE_FACES:
                poly = [verts[i] for i in idxs]
                ux, uy, uz = poly[1][0]-poly[0][0], poly[1][1]-poly[0][1], poly[1][2]-poly[0][2]
                vx, vy, vz = poly[2][0]-poly[0][0], poly[2][1]-poly[0][1], poly[2][2]-poly[0][2]
                nx = uy*vz - uz*vy; ny = uz*vx - ux*vz; nz = ux*vy - uy*vx
                fx = (poly[0][0]+poly[1][0]+poly[2][0]+poly[3][0])*0.25 - cx
                fy = (poly[0][1]+poly[1][1]+poly[2][1]+poly[3][1])*0.25 - cy
                fz = (poly[0][2]+poly[1][2]+poly[2][2]+poly[3][2])*0.25 - cz
                if nx*fx + ny*fy + nz*fz < 0:
                    nx, ny, nz = -nx, -ny, -nz
                nl = math.sqrt(nx*nx + ny*ny + nz*nz) or 1.0
                faces.append((poly, (nx/nl, ny/nl, nz/nl), int(st)))

    return faces, (min(xs), max(xs), min(ys), max(ys), min(zs), max(zs))


def raster_tri(buf: bytearray, zbuf: list[float], size: int,
               p0: tuple[float, float, float], p1: tuple[float, float, float], p2: tuple[float, float, float],
               col: tuple[int, int, int, int]) -> None:
    x0, y0, z0 = p0; x1, y1, z1 = p1; x2, y2, z2 = p2
    area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
    if abs(area) < 1e-4:
        return
    if area < 0:
        x1, y1, z1, x2, y2, z2 = x2, y2, z2, x1, y1, z1
        area = -area
    inv = 1.0 / area
    minx = max(0, int(math.floor(min(x0, x1, x2))))
    maxx = min(size - 1, int(math.ceil(max(x0, x1, x2))))
    miny = max(0, int(math.floor(min(y0, y1, y2))))
    maxy = min(size - 1, int(math.ceil(max(y0, y1, y2))))
    r, g, b, a = col
    for py in range(miny, maxy + 1):
        fy = py + 0.5
        row = py * size
        for px in range(minx, maxx + 1):
            fx = px + 0.5
            w0 = (x1 - fx) * (y2 - fy) - (x2 - fx) * (y1 - fy)
            if w0 < -1e-4: continue
            w1 = (x2 - fx) * (y0 - fy) - (x0 - fx) * (y2 - fy)
            if w1 < -1e-4: continue
            w2 = (x0 - fx) * (y1 - fy) - (x1 - fx) * (y0 - fy)
            if w2 < -1e-4: continue
            z = (w0 * z0 + w1 * z1 + w2 * z2) * inv
            idx = row + px
            if z > zbuf[idx]:
                zbuf[idx] = z
                o = idx * 4
                buf[o] = r; buf[o + 1] = g; buf[o + 2] = b; buf[o + 3] = a


def render_rig(rig: list[dict], size: int, yaw_deg: float, pitch_deg: float,
               bg=(26, 30, 36, 255), margin: float = 0.84) -> Canvas:
    faces, (minx, maxx, miny, maxy, minz, maxz) = collect_world_faces(rig)
    cx = (minx + maxx) * 0.5
    cy = (miny + maxy) * 0.5
    cz = (minz + maxz) * 0.5

    cyaw, syaw = math.cos(math.radians(yaw_deg)), math.sin(math.radians(yaw_deg))
    cpit, spit = math.cos(math.radians(pitch_deg)), math.sin(math.radians(pitch_deg))

    def cam_xform(p):
        x, y, z = p[0] - cx, p[1] - cy, p[2] - cz
        x1 = x * cyaw - z * syaw
        z1 = x * syaw + z * cyaw
        y2 = y * cpit - z1 * spit
        z2 = y * spit + z1 * cpit
        return (x1, y2, z2)

    def cam_norm(n):
        x, y, z = n
        x1 = x * cyaw - z * syaw
        z1 = x * syaw + z * cyaw
        y2 = y * cpit - z1 * spit
        z2 = y * spit + z1 * cpit
        return (x1, y2, z2)

    light = (0.36, 0.72, 0.60)
    ll = math.sqrt(sum(c*c for c in light))
    light = tuple(c / ll for c in light)

    vis = []
    px_all, py_all = [], []
    for poly, norm, st in faces:
        cn = cam_norm(norm)
        if cn[2] <= -0.02:
            continue
        cp = [cam_xform(v) for v in poly]
        for v in cp:
            px_all.append(v[0]); py_all.append(v[1])
        r, g, b = STRIPE_RGB[st]
        ndotl = max(0.0, cn[0]*light[0] + cn[1]*light[1] + cn[2]*light[2])
        if st in EMISSIVE:
            shade = 0.92 + 0.14 * ndotl
        else:
            shade = 0.42 + 0.68 * ndotl + (0.08 if cn[1] > 0.5 else 0.0)
        col = (clamp(int(r * shade)), clamp(int(g * shade)), clamp(int(b * shade)), 255)
        vis.append((cp, col, st))

    span = max(max(px_all) - min(px_all), max(py_all) - min(py_all), 1.0)
    midx = (max(px_all) + min(px_all)) * 0.5
    midy = (max(py_all) + min(py_all)) * 0.5
    scale = (size * margin) / span

    img = Canvas(size, size, bg)
    zbuf = [-1e9] * (size * size)
    for cp, col, _ in vis:
        pts = [((v[0] - midx) * scale + size * 0.5, size * 0.5 - (v[1] - midy) * scale, v[2]) for v in cp]
        raster_tri(img.data, zbuf, size, pts[0], pts[1], pts[2], col)
        raster_tri(img.data, zbuf, size, pts[0], pts[2], pts[3], col)
    return img


def render_summon_icon(unit: dict, rig: list[dict]) -> Canvas:
    """Create a crisp 32x32 pixel-art summon item icon faithful to the unit's 3D model."""
    yaw, pitch = unit["cam"]
    hi = render_rig(rig, 128, yaw, pitch, bg=(0, 0, 0, 0), margin=0.88)
    box = hi.bbox()
    cropped = hi.crop(box)
    # Fit proportionally inside 27x27, slightly tucked lower-right to stay clear of top-left tier emblem
    cw, ch = cropped.w, cropped.h
    fit = 27
    if cw >= ch:
        nw = fit
        nh = max(1, round(ch * fit / cw))
    else:
        nh = fit
        nw = max(1, round(cw * fit / ch))
    small = cropped.resize_box(nw, nh)

    # Slight contrast + saturation boost & hard alpha cutoff for crisp Minecraft pixel look
    sprite = Canvas(32, 32, (0, 0, 0, 0))
    ox = (32 - nw) // 2 + (1 if nw <= 26 else 0)
    oy = (32 - nh) // 2 + (1 if nh <= 26 else 0)
    for y in range(nh):
        for x in range(nw):
            r, g, b, a = small.get(x, y)
            if a >= 104:
                r = clamp(int((r - 110) * 1.18 + 118))
                g = clamp(int((g - 110) * 1.18 + 118))
                b = clamp(int((b - 110) * 1.18 + 118))
                sprite.put(ox + x, oy + y, (r, g, b, 255))

    # Crisp 1px dark industrial ink outline (#131922) around sprite
    out = Canvas(32, 32, (0, 0, 0, 0))
    ink = (19, 25, 34, 255)
    for y in range(32):
        for x in range(32):
            if sprite.get(x, y)[3] > 0:
                out.put(x, y, sprite.get(x, y))
            else:
                for dx, dy in ((-1,0),(1,0),(0,-1),(0,1),(-1,-1),(1,-1),(-1,1),(1,1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < 32 and 0 <= ny < 32 and sprite.get(nx, ny)[3] > 0:
                        out.put(x, y, ink)
                        break

    # Compact hostile-legion tier emblem in top-left corner (clear of stack count & silhouette)
    tier = unit["tier"]
    if tier == 4:
        # Crisp 7x7 elite boss crimson-gold diamond emblem (0..6)
        for y in range(7):
            span = 3 - abs(y - 3)
            for x in range(3 - span, 3 + span + 1):
                out.put(x, y, (20, 14, 18, 255))
        for y in range(1, 6):
            span = 2 - abs(y - 3)
            for x in range(3 - span, 3 + span + 1):
                out.put(x, y, (238, 52, 42, 255))
        out.rect(2, 2, 4, 4, (255, 204, 78, 255))
        out.put(3, 3, (255, 248, 210, 255))
    else:
        w = 2 + tier * 3
        out.rect(0, 0, w, 3, (19, 22, 28, 255))
        for i in range(tier):
            px = 1 + i * 3
            col = (248, 62, 48, 255) if i == tier - 1 else (232, 130, 44, 255)
            out.rect(px, 1, px + 1, 2, col)

    return out


def build_contact_sheets(rigs: dict[str, list[dict]], icons: dict[str, Canvas], out_dir: Path) -> None:
    out_dir.mkdir(parents=True, exist_ok=True)

    # 1. 3D Multi-angle preview sheet (5 cols x 4 rows: front-3/4 + rear-3/4)
    cell = 176
    sheet = Canvas(5 * cell, 4 * cell, (20, 23, 28, 255))
    for idx, u in enumerate(UNITS):
        rig = rigs[u["id"]]
        col = idx % 5
        row_block = (idx // 5) * 2
        yaw, pitch = u["cam"]
        front = render_rig(rig, cell - 16, yaw, pitch, bg=(28, 32, 38, 255), margin=0.84)
        rear  = render_rig(rig, cell - 16, yaw + 180, pitch, bg=(22, 26, 32, 255), margin=0.84)
        x0 = col * cell; y0 = row_block * cell
        sheet.paste(front, x0 + 8, y0 + 12, alpha_blend=False)
        sheet.paste(rear,  x0 + 8, y0 + cell + 12, alpha_blend=False)
        _, (minx, maxx, miny, maxy, minz, maxz) = collect_world_faces(rig)
        s = u["scale"]
        vw = (maxx - minx) / 16.0 * s
        vh = (maxy - miny) / 16.0 * s
        short = u["id"].replace("best_", "")
        draw_text(sheet, x0 + 8, y0 + 4, f"{short} F {vw:.1f}X{vh:.1f} Y{miny:.1f}", (235, 238, 242, 255))
        draw_text(sheet, x0 + 8, y0 + cell + 4, f"{short} R TGT {u['w']}X{u['h']}", (180, 192, 206, 255))
    sheet.save_png(out_dir / "legion_3d_preview.png")

    # 2. Summon icon contact sheet (5x2 grid at 4x nearest zoom on MC slot grey)
    ic_cell = 152
    isheet = Canvas(5 * ic_cell, 2 * ic_cell, (198, 198, 198, 255))
    for idx, u in enumerate(UNITS):
        c, r = idx % 5, idx // 5
        x0, y0 = c * ic_cell, r * ic_cell
        isheet.rect(x0 + 10, y0 + 18, x0 + 141, y0 + 149, (139, 139, 139, 255))
        isheet.box_outline(x0 + 10, y0 + 18, x0 + 141, y0 + 149, (55, 55, 55, 255), 2)
        zoom = icons[u["id"]].resize_nearest(128, 128)
        isheet.paste(zoom, x0 + 12, y0 + 20, alpha_blend=True)
        short = u["id"].replace("best_", "")
        draw_text(isheet, x0 + 12, y0 + 6, f"{short} T{u['tier']}", (24, 24, 28, 255))
    isheet.save_png(out_dir / "legion_icons_preview.png")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--preview-dir", type=Path, default=None)
    args = parser.parse_args()

    RIGS.mkdir(parents=True, exist_ok=True)
    ENTITY_TEX.mkdir(parents=True, exist_ok=True)
    ITEM_TEX.mkdir(parents=True, exist_ok=True)
    ITEM_MODELS.mkdir(parents=True, exist_ok=True)

    base_tex, glow_tex = build_legion_textures()
    base_tex.save_png(ENTITY_TEX / "best_legion.png")
    glow_tex.save_png(ENTITY_TEX / "best_legion_glow.png")

    rigs: dict[str, list[dict]] = {}
    icons: dict[str, Canvas] = {}
    for u in UNITS:
        uid = u["id"]
        rig = u["rig"]()
        rigs[uid] = rig
        lines = ["["]
        for i, j in enumerate(rig):
            comma = "," if i + 1 < len(rig) else ""
            lines.append("  " + json.dumps(j, separators=(",", ":")) + comma)
        lines.append("]\n")
        (RIGS / f"{uid}.json").write_text("\n".join(lines), encoding="utf-8")

        icon = render_summon_icon(u, rig)
        icons[uid] = icon
        egg_id = f"{uid}_spawn_egg"
        icon.save_png(ITEM_TEX / f"{egg_id}.png")
        model = {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": f"starfall_blueprint:item/{egg_id}"},
        }
        (ITEM_MODELS / f"{egg_id}.json").write_text(json.dumps(model, indent=2) + "\n", encoding="utf-8")

        _, (minx, maxx, miny, maxy, minz, maxz) = collect_world_faces(rig)
        s = u["scale"]
        print(f"  {uid:20s} ({u['zh']}) | joints={len(rig):2d} | visual={(maxx-minx)/16*s:.2f}w x {(maxy-miny)/16*s:.2f}h x {(maxz-minz)/16*s:.2f}d | ground_y={miny:+.2f}")

    if args.preview_dir:
        build_contact_sheets(rigs, icons, args.preview_dir)
        print(f"Preview sheets written to {args.preview_dir}")
    print(f"Generated textures, {len(UNITS)} rigs, and {len(UNITS)} summon icons.")


if __name__ == "__main__":
    main()
