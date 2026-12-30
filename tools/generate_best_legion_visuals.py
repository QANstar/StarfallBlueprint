"""Generate high-detail textures, articulated JSON rigs, 3D preview sheets, and crisp 32x32 summon icons
for the 10 Best Rogue Mechanical Legion units.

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
# 0. Pure-Python RGBA Canvas & PNG Encoder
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
#    Sharper bevels, industrial rivets, weathered steel grain, rust-red warpaint,
#    black-amber hazard stripes, and high-luminance crimson/molten emissives.
# ---------------------------------------------------------------------------

def build_legion_textures() -> tuple[Canvas, Canvas]:
    rng = random.Random(8192)
    base = Canvas(128, 256, (0, 0, 0, 255))
    glow = Canvas(128, 256, (0, 0, 0, 0))

    stripes = [
        (60, 67, 75),     # 0: heavy slate-gunmetal armor
        (162, 170, 178),  # 1: brushed cold steel / bare hydraulics / blades
        (30, 34, 40),     # 2: deep oiled frame & cooling louvers
        (144, 52, 42),    # 3: weathered rust-crimson war armor
        (214, 114, 34),   # 4: industrial hazard amber-orange armor
        (252, 128, 30),   # 5: molten furnace core / slag [EMISSIVE]
        (22, 26, 32),     # 6: armored visor glass & tread rubber
        (252, 42, 38),    # 7: crimson scanner eye / laser optic [EMISSIVE]
    ]

    for idx, (r, g, b) in enumerate(stripes):
        y0 = idx * 32
        for ly in range(32):
            for x in range(128):
                n = rng.randint(-5, 5)
                if idx in (0, 1, 3, 4):
                    tx, ty = x % 16, ly % 16
                    # Crisp beveled panel seam + corner bolts
                    if tx == 0 or ty == 0:
                        n += 18
                    elif tx == 15 or ty == 15:
                        n -= 26
                    elif tx in (2, 13) and ty in (2, 13):
                        n += 28 if (tx == 2 and ty == 2) else -22
                    # Subtle directional steel grain
                    if idx == 1:
                        n += 11 if ly % 4 == 1 else (-8 if ly % 4 == 3 else 0)
                        if (x + ly) % 19 == 0 and tx not in (0, 15):
                            n += 12
                    elif idx == 0:
                        # Faint armor weathering & weld streak
                        if (x * 5 + ly * 3) % 41 == 0:
                            n -= 12
                        elif (x + ly * 2) % 31 == 0 and tx not in (0, 15):
                            n += 14
                    elif idx == 3:
                        # Oxidized rust mottling
                        if (x * 3 + ly * 2) % 23 == 0:
                            n -= 18
                        elif (x + ly * 4) % 37 == 0:
                            n += 14
                    elif idx == 4:
                        # Sharp industrial diagonal hazard chevrons along lower half
                        if 18 <= ly <= 30:
                            if ((x + ly) // 4) % 2 == 0:
                                base.put(x, y0 + ly, (clamp(36 + n // 2), clamp(38 + n // 2), clamp(44 + n // 2), 255))
                                continue
                    base.put(x, y0 + ly, (clamp(r + n), clamp(g + n), clamp(b + n), 255))
                elif idx == 2:
                    # Ribbed chassis & ventilation grill
                    rib = -10 if (ly % 4 == 0 or x % 8 == 0) else (7 if ly % 4 == 2 else 2)
                    base.put(x, y0 + ly, (clamp(r + n // 2 + rib), clamp(g + n // 2 + rib), clamp(b + n // 2 + rib), 255))
                elif idx == 6:
                    # Dark tinted optical visor / deep tread ribs
                    diag = (x + ly) % 16
                    s = 18 if diag in (0, 1) else (-10 if ly % 4 == 0 else 0)
                    base.put(x, y0 + ly, (clamp(r + n // 2 + s), clamp(g + n // 2 + s), clamp(b + n // 2 + s), 255))
                elif idx == 5:
                    # Incandescent molten orange-gold plasma core
                    band = 28 if (ly % 6 in (2, 3)) else (-16 if ly % 6 == 0 else 6)
                    col = (clamp(r + band), clamp(g + int(band * 1.55) + n // 2), clamp(b + max(0, band * 2) + n // 3), 255)
                    base.put(x, y0 + ly, col)
                    glow.put(x, y0 + ly, col)
                elif idx == 7:
                    # Crisp bright crimson sensor core
                    band = 24 if (ly % 8 in (3, 4)) else -12
                    col = (clamp(r + band), clamp(g + (42 if band > 0 else -10)), clamp(b + (32 if band > 0 else -8)), 255)
                    base.put(x, y0 + ly, col)
                    glow.put(x, y0 + ly, col)

    # Battle scratches & panel numbering scuffs on gunmetal & rust-red plates
    for y_off, sc_hi, sc_lo in ((0, (108, 118, 128, 255), (36, 40, 46, 255)),
                                 (96, (186, 94, 78, 255), (96, 30, 24, 255))):
        for sx, sy, dx, dy in ((14, 6, 5, 2), (48, 20, 6, 2), (82, 8, 4, 2), (110, 21, 5, 1)):
            base.line(sx, y_off + sy, sx + dx, y_off + sy + dy, sc_hi)
            base.line(sx, y_off + sy + 1, sx + dx, y_off + sy + dy + 1, sc_lo)

    return base, glow


# ---------------------------------------------------------------------------
# 2. High-Detail Articulated Rig Definitions (10 Rogue Mechanical Legion Units)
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


def add_biped_legs(parts: list[dict], hip_x: float, hip_y: float,
                   thigh_h: float, shin_h: float, foot_h: float,
                   w: float, reverse: bool = False,
                   knee_accent: int = S_ORNG, claw_toes: bool = False) -> None:
    """Reusable multi-joint biped leg builder (thigh -> shin -> foot) with clean knee/ankle articulation."""
    t_ang = -16.0 if reverse else -6.0
    s_ang = 32.0 if reverse else 10.0
    f_ang = -(t_ang + s_ang)
    hw = w * 0.5
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"thigh_{tag}", "body", [side * hip_x, hip_y, 0.0], [t_ang, 0, side * (3 if reverse else 0)], [
            [S_FRAME, -hw * 0.78, -1.0, -hw * 0.78, w * 0.78, thigh_h + 1.0, w * 0.78],
            [S_ARMOR, -hw,        0.2,  -hw * 1.08, w,        thigh_h * 0.78, w * 1.04],
            [S_RUST,  -hw * 0.82, 0.8,  -hw * 1.24, w * 0.82, thigh_h * 0.54, 1.2],
            [S_IRON,  side * hw * 0.72 - 0.5, 0.8, -0.8, 1.0, thigh_h * 0.72, 1.8],
        ]))
        parts.append(joint(f"shin_{tag}", f"thigh_{tag}", [0.0, thigh_h - 0.4, -0.4 if reverse else 0.2], [s_ang, 0, 0], [
            [S_FRAME, -hw * 0.72, -1.0, -hw * 0.72, w * 0.72, shin_h + 0.8, w * 0.72],
            [knee_accent, -hw * 0.90, -1.2, -hw * 1.15, w * 0.90, 2.2, 1.6],
            [S_ARMOR, -hw * 0.96, 1.2,  -hw * 1.04, w * 0.96, shin_h - 1.8, w * 1.02],
            [S_RUST,  -hw * 0.76, 2.0,  -hw * 1.20, w * 0.76, shin_h * 0.48, 1.2],
            [S_IRON,  -hw * 0.48, 1.0,   hw * 0.60, w * 0.48, shin_h * 0.72, 1.4],
        ]))
        foot_boxes = [
            [S_FRAME, -hw * 1.06, -0.6, -hw * 1.10, w * 1.06, foot_h + 0.4, w * 1.28],
            [S_ARMOR, -hw * 1.20,  0.2, -hw * 1.50, w * 1.20, foot_h - 0.2, w * 1.85],
            [S_RUST,  -hw * 0.80,  0.4,  hw * 0.85, w * 0.80, foot_h - 0.4, 2.2],
        ]
        if claw_toes:
            foot_boxes.extend([
                [S_IRON, -hw * 1.16, 0.4, -hw * 2.15, w * 0.42, foot_h - 0.4, 2.6],
                [S_IRON,  hw * 0.32, 0.4, -hw * 2.15, w * 0.42, foot_h - 0.4, 2.6],
            ])
        else:
            foot_boxes.append([S_IRON, -hw * 1.00, 0.4, -hw * 1.80, w * 1.00, foot_h - 0.4, 1.8])
        parts.append(joint(f"foot_{tag}", f"shin_{tag}", [0.0, shin_h - 0.4, 0.4 if reverse else -0.2], [f_ang, 0, 0], foot_boxes))


def rig_saw_spider() -> list[dict]:
    """锯蛛 best_saw_spider: 6-legged predatory twin-saw cutter arachnid (scale 1.0)."""
    parts = []
    parts.append(joint("body", "root", [0, 16.84, 0], [4, 0, 0], [
        [S_FRAME, -4.4, -1.8, -5.4, 8.8, 3.4, 10.6],
        [S_ARMOR, -5.2, -3.2, -4.4, 10.4, 2.0, 8.6],
        [S_RUST,  -3.8, -4.0, -3.2, 7.6, 1.4, 6.4],
        [S_ORNG,  -4.8, -2.6, -5.6, 9.6, 1.1, 1.6],
        [S_IRON,  -5.5, -0.6, -3.0, 11.0, 0.9, 6.0],
    ]))
    parts.append(joint("head", "body", [0, -1.4, -5.4], [8, 0, 0], [
        [S_ARMOR, -3.4, -1.8, -2.6, 6.8, 3.0, 3.0],
        [S_RUST,  -2.8, -2.3, -2.2, 5.6, 0.9, 2.4],
        [S_DARK,  -2.8, -1.0, -2.9, 5.6, 1.5, 0.8],
        [S_EYE,   -2.4, -0.7, -3.1, 1.6, 0.8, 0.5],
        [S_EYE,    0.8, -0.7, -3.1, 1.6, 0.8, 0.5],
        [S_EYE,   -0.5, -1.2, -3.1, 1.0, 0.6, 0.5],
        [S_IRON,  -2.4,  0.8, -3.2, 1.0, 0.8, 2.0],
        [S_IRON,   1.4,  0.8, -3.2, 1.0, 0.8, 2.0],
    ]))
    parts.append(joint("core", "body", [0, -1.0, 4.8], [-14, 0, 0], [
        [S_FRAME, -3.4, -2.4, 0.0, 6.8, 4.4, 5.6],
        [S_RUST,  -3.9, -3.0, 0.4, 7.8, 1.8, 4.8],
        [S_CORE,  -2.6, -1.4, 1.2, 5.2, 2.8, 4.6],
        [S_IRON,  -3.2, -1.8, 2.2, 6.4, 0.6, 0.8],
        [S_IRON,  -3.2,  0.0, 4.0, 6.4, 0.6, 0.8],
        [S_EYE,   -0.8, -2.6, 5.2, 1.6, 0.9, 0.7],
    ]))
    # Oversized forward twin buzzsaws with notched teeth & bright metallic sheen
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"arm_{tag}", "body", [side * 4.8, -0.6, -4.8], [4, side * -14, 0], [
            [S_FRAME, -1.1, -1.1, -4.8, 2.2, 2.2, 5.4],
            [S_IRON,  -0.6, -0.6, -6.4, 1.2, 1.2, 6.6],
            [S_RUST,  -1.6, -2.4, -7.2, 3.2, 1.5, 4.4],
            [S_ORNG,  -1.4, -2.6, -6.4, 2.8, 0.6, 2.6],
        ]))
        parts.append(joint(f"saw_{tag}", f"arm_{tag}", [0, 0.0, -6.8], [0, 0, 0], [
            [S_IRON,  -0.35, -3.2, -3.2, 0.7, 6.4, 6.4],
            [S_IRON,  -0.25, -4.0, -1.2, 0.5, 8.0, 2.4],
            [S_IRON,  -0.25, -1.2, -4.0, 0.5, 2.4, 8.0],
            [S_IRON,  -0.25, -3.5, -2.6, 0.5, 7.0, 5.2],
            [S_FRAME, -0.65, -1.1, -1.1, 1.3, 2.2, 2.2],
            [S_CORE,  -0.75, -0.5, -0.5, 1.5, 1.0, 1.0],
        ]))
    # 6 articulated arachnid legs (front, middle, rear pairs)
    leg_cfg = [
        ("fl", -1, -3.4, -30), ("fr", 1, -3.4, 30),
        ("ml", -1,  0.0,   0), ("mr", 1,  0.0,  0),
        ("bl", -1,  3.4,  28), ("br", 1,  3.4, -28),
    ]
    for tag, side, zoff, yrot in leg_cfg:
        parts.append(joint(f"leg_{tag}", "body", [side * 4.6, 0.2, zoff], [0, yrot, side * -32], [
            [S_FRAME, 0.0 if side > 0 else -5.0, -0.9, -0.9, 5.0, 1.8, 1.8],
            [S_ARMOR, 0.6 if side > 0 else -4.6, -1.4, -1.1, 4.0, 1.4, 2.2],
            [S_IRON,  1.2 if side > 0 else -4.2,  0.4, -0.5, 3.0, 0.6, 1.0],
        ]))
        parts.append(joint(f"shin_{tag}", f"leg_{tag}", [side * 4.8, 0.0, 0], [0, 0, side * 48], [
            [S_IRON,  -0.65, 0.0, -0.65, 1.3, 9.2, 1.3],
            [S_RUST,  -1.10, 1.0, -1.10, 2.2, 3.8, 2.2],
            [S_FRAME, -0.85, 7.6, -1.10, 1.7, 1.6, 2.2],
        ]))
    return parts


def rig_thunder_mine() -> list[dict]:
    """鸣雷 best_thunder_mine: armored dual-wheel rolling blast core with open roll-cage (scale 1.0)."""
    parts = []
    parts.append(joint("body", "root", [0, 17.5, 0], [0, 0, 0], [
        # Central exposed incandescent blast core inside heavy steel roll-cage
        [S_CORE,  -3.8, -3.8, -3.8, 7.6, 7.6, 7.6],
        [S_FRAME, -4.4, -4.6, -4.6, 8.8, 1.4, 9.2],
        [S_FRAME, -4.4,  3.2, -4.6, 8.8, 1.4, 9.2],
        [S_FRAME, -4.4, -4.4, -4.6, 1.4, 8.8, 1.4],
        [S_FRAME,  3.0, -4.4, -4.6, 1.4, 8.8, 1.4],
        [S_FRAME, -4.4, -4.4,  3.2, 1.4, 8.8, 1.4],
        [S_FRAME,  3.0, -4.4,  3.2, 1.4, 8.8, 1.4],
        [S_ARMOR, -4.2, -5.2, -2.6, 8.4, 1.6, 5.2],
        [S_RUST,  -4.0, -2.4, -5.2, 8.0, 4.8, 1.0],
        [S_CORE,  -2.6, -2.2, -5.4, 5.2, 4.4, 0.5],
        [S_FRAME, -2.8, -0.45, -5.65, 5.6, 0.9, 0.45],
        [S_FRAME, -0.45, -2.4, -5.65, 0.9, 4.8, 0.45],
        [S_ORNG,  -4.6, -1.0, -4.8, 9.2, 2.0, 9.6],
        [S_IRON,  -6.2, -1.4, -1.4, 12.4, 2.8, 2.8],
    ]))
    parts.append(joint("beacon", "body", [0, -5.2, 0], [0, 0, 0], [
        [S_FRAME, -2.4, -1.2, -2.4, 4.8, 1.4, 4.8],
        [S_IRON,  -1.8, -2.2, -1.8, 3.6, 1.2, 3.6],
        [S_EYE,   -1.4, -3.6, -1.4, 2.8, 2.2, 2.8],
        [S_IRON,  -2.6, -5.6,  1.2, 0.6, 5.0, 0.6],
        [S_IRON,   2.0, -5.6,  1.2, 0.6, 5.0, 0.6],
        [S_EYE,   -2.8, -6.2,  1.0, 1.0, 0.9, 1.0],
        [S_EYE,    1.8, -6.2,  1.0, 1.0, 0.9, 1.0],
    ]))
    # Heavy octagonal cleated blast wheels (radius 6.5 -> bottom at 24.0)
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"wheel_{tag}", "body", [side * 5.8, 0, 0], [0, 0, 0], [
            [S_DARK,  -1.3, -5.8, -4.2, 2.6, 11.6, 8.4],
            [S_DARK,  -1.3, -4.2, -5.8, 2.6, 8.4, 11.6],
            [S_DARK,  -1.1, -6.5, -2.0, 2.2, 13.0, 4.0],
            [S_DARK,  -1.1, -2.0, -6.5, 2.2, 4.0, 13.0],
            [S_ARMOR, -1.5, -3.4, -3.4, 3.0, 6.8, 6.8],
            [S_ORNG,  -1.7, -0.8, -4.0, 3.4, 1.6, 8.0],
            [S_ORNG,  -1.7, -4.0, -0.8, 3.4, 8.0, 1.6],
            [S_IRON,  -1.9, -1.8, -1.8, 3.8, 3.6, 3.6],
            [S_RUST,  -2.0, -0.9, -0.9, 4.0, 1.8, 1.8],
        ]))
    parts.append(joint("skid", "body", [0, 2.2, 4.4], [-18, 0, 0], [
        [S_IRON, -2.2, -0.6, 0.0, 1.0, 1.2, 4.6],
        [S_IRON,  1.2, -0.6, 0.0, 1.0, 1.2, 4.6],
        [S_RUST, -2.6, -0.2, 3.6, 5.2, 1.6, 1.6],
    ]))
    return parts


def rig_recon_wing() -> list[dict]:
    """巡翼 best_recon_wing: swept-wing stealth recon drone with tilting ducted VTOL pods & 3-axis optic ball."""
    parts = []
    parts.append(joint("body", "root", [0, 15.0, 0], [0, 0, 0], [
        [S_ARMOR, -3.0, -1.8, -6.6, 6.0, 3.2, 13.2],
        [S_RUST,  -2.2, -2.6, -5.2, 4.4, 1.4, 10.2],
        [S_ARMOR, -2.0, -1.2, -9.8, 4.0, 2.2, 3.8],
        [S_DARK,  -1.6, -0.8, -10.1, 3.2, 1.0, 0.8],
        [S_EYE,   -1.2, -0.6, -10.3, 2.4, 0.6, 0.5],
        [S_ORNG,  -2.4, -2.0, -7.2, 4.8, 0.8, 2.2],
        [S_FRAME, -2.6, -1.2,  5.8, 5.2, 2.6, 3.4],
        [S_IRON,  -2.4, -0.8,  8.6, 1.8, 1.8, 1.8],
        [S_IRON,   0.6, -0.8,  8.6, 1.8, 1.8, 1.8],
        [S_CORE,  -2.1, -0.5,  9.8, 1.2, 1.2, 0.9],
        [S_CORE,   0.9, -0.5,  9.8, 1.2, 1.2, 0.9],
        # Twin V-angled vertical stabilizers
        [S_ARMOR, -3.2, -5.2,  3.2, 0.9, 4.0, 4.4],
        [S_ARMOR,  2.3, -5.2,  3.2, 0.9, 4.0, 4.4],
        [S_EYE,   -3.3, -5.6,  6.8, 1.1, 0.8, 0.9],
        [S_EYE,    2.2, -5.6,  6.8, 1.1, 0.8, 0.9],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"wing_{tag}", "body", [side * 2.8, -0.8, -1.4], [0, side * 24, side * 8], [
            [S_FRAME, 0 if side > 0 else -3.2, -0.7, -2.2, 3.2, 1.4, 5.0],
            [S_ARMOR, 0 if side > 0 else -11.4, -0.6, -1.8, 11.4, 1.0, 5.4],
            [S_RUST,  (2.4 if side > 0 else -8.8), -0.9, -0.8, 6.4, 0.6, 3.6],
            [S_ORNG,  (7.4 if side > 0 else -9.8), -0.8, -1.4, 2.4, 1.2, 4.6],
            [S_IRON,  (1.2 if side > 0 else -6.4),  0.4, -0.8, 5.2, 0.6, 1.0],
        ]))
        parts.append(joint(f"tip_{tag}", f"wing_{tag}", [side * 11.2, -0.2, 0.6], [0, 0, side * -34], [
            [S_ARMOR, -0.6, -2.8, -2.2, 1.2, 5.0, 4.8],
            [S_EYE,   -0.7, -1.4, -2.5, 1.4, 0.9, 1.8],
        ]))
        # Tilting under-wing VTOL ducted fan pod
        parts.append(joint(f"thruster_{tag}", f"wing_{tag}", [side * 5.2, 1.2, 0.4], [0, 0, 0], [
            [S_FRAME, -1.6, -1.2, -1.8, 3.2, 2.4, 3.6],
            [S_IRON,  -1.8, -0.8, -1.4, 3.6, 1.6, 2.8],
            [S_CORE,  -1.1,  0.8, -1.1, 2.2, 0.7, 2.2],
        ]))
    parts.append(joint("head", "body", [0, 2.0, -3.4], [0, 0, 0], [
        [S_IRON,  -1.0, -0.8, -1.0, 2.0, 1.2, 2.0],
        [S_FRAME, -2.6,  0.2, -2.6, 5.2, 3.6, 5.2],
        [S_ARMOR, -2.8,  0.6, -2.0, 5.6, 2.6, 4.0],
        [S_DARK,  -2.0,  0.9, -3.0, 4.0, 2.2, 0.9],
        [S_EYE,   -1.3,  1.3, -3.3, 2.6, 1.4, 0.6],
        [S_ORNG,   1.8,  1.3, -2.8, 1.0, 1.0, 1.8],
    ]))
    return parts


def rig_rivet_guard() -> list[dict]:
    """铆骑 best_rivet_guard: articulated military automaton with long rivet carbine & forearm buckler."""
    parts = []
    parts.append(joint("body", "root", [0, 11.4, 0], [0, 0, 0], [
        [S_FRAME, -3.8, -1.6, -2.6, 7.6, 3.2, 5.2],
        [S_ARMOR, -4.4, -1.0, -3.2, 8.8, 2.2, 6.4],
        [S_RUST,  -1.6,  0.8, -3.5, 3.2, 2.2, 1.8],
    ]))
    parts.append(joint("torso", "body", [0, -1.6, 0], [3, 0, 0], [
        [S_FRAME, -4.6, -9.8, -3.0, 9.2, 9.8, 6.0],
        [S_ARMOR, -5.6, -10.2, -4.0, 11.2, 7.0, 7.8],
        [S_RUST,  -4.4, -9.4, -4.6, 8.8, 4.4, 1.4],
        [S_ORNG,  -3.8, -8.4, -4.9, 7.6, 1.2, 0.6],
        [S_CORE,  -1.5, -6.2, -4.8, 3.0, 1.3, 0.6],
        # Rear compact battery pack + twin cables
        [S_FRAME, -4.0, -9.4,  3.6, 8.0, 8.2, 3.6],
        [S_RUST,  -3.4, -8.8,  6.4, 6.8, 4.4, 1.4],
        [S_IRON,  -3.2, -3.8,  6.0, 2.0, 2.8, 1.4],
        [S_IRON,   1.2, -3.8,  6.0, 2.0, 2.8, 1.4],
        [S_CORE,  -1.0, -7.2,  7.5, 2.0, 2.4, 0.5],
    ]))
    parts.append(joint("head", "torso", [0, -10.4, -0.4], [-3, 0, 0], [
        [S_ARMOR, -3.4, -5.8, -3.6, 6.8, 5.6, 7.2],
        [S_RUST,  -3.9, -6.5, -4.3, 7.8, 1.7, 8.2],
        [S_DARK,  -3.1, -4.2, -4.1, 6.2, 2.0, 1.0],
        [S_EYE,   -2.7, -3.6, -4.4, 5.4, 0.9, 0.6],
        [S_IRON,  -4.0, -4.8, -1.0, 0.8, 2.4, 2.4],
        [S_IRON,   3.2, -9.8,  1.2, 0.7, 6.2, 0.7],
        [S_EYE,    3.1, -10.2, 1.1, 0.9, 0.7, 0.9],
    ]))
    parts.append(joint("arm_r", "torso", [6.8, -8.4, 0], [-22, 0, -5], [
        [S_RUST,  -2.2, -2.4, -2.8, 4.8, 4.6, 5.6],
        [S_ORNG,  -1.8, -2.6, -2.4, 4.0, 0.8, 4.8],
        [S_FRAME, -1.4,  2.0, -1.4, 2.8, 5.2, 2.8],
        [S_ARMOR, -1.8,  5.6, -3.2, 3.8, 3.8, 5.6],
    ]))
    # Dedicated recoil gun joint for firing animation
    parts.append(joint("gun_r", "arm_r", [0.2, 7.4, -3.2], [0, 0, 0], [
        [S_ARMOR, -2.0, -2.0, -6.2, 4.2, 4.0, 9.6],
        [S_RUST,  -1.6, -2.8, -5.2, 3.4, 1.2, 7.4],
        [S_IRON,  -1.0, -1.1, -16.0, 2.0, 2.0, 10.2],
        [S_FRAME, -1.5, -1.6, -16.8, 3.0, 3.0, 2.0],
        [S_CORE,  -1.2, -0.5, -11.4, 2.4, 0.9, 3.6],
        [S_ORNG,  -2.6,  1.2, -3.8, 5.4, 3.6, 3.6],
    ]))
    parts.append(joint("arm_l", "torso", [-6.6, -8.4, 0], [-16, 8, 4], [
        [S_ARMOR, -2.6, -2.2, -2.6, 4.8, 4.2, 5.2],
        [S_FRAME, -1.4,  1.8, -1.4, 2.8, 5.2, 2.8],
        [S_ARMOR, -2.4,  5.8, -4.8, 3.6, 3.8, 7.0],
        [S_RUST,  -3.2,  4.4, -9.8, 1.4, 6.2, 7.2],
        [S_ORNG,  -3.4,  6.2, -9.0, 0.6, 2.4, 5.4],
        [S_IRON,  -1.6,  8.4, -9.6, 1.4, 1.4, 5.0],
    ]))
    add_biped_legs(parts, hip_x=3.0, hip_y=0.6, thigh_h=5.2, shin_h=5.6, foot_h=2.0, w=3.8, reverse=False)
    return parts


def rig_slag_thrower() -> list[dict]:
    """熔渣 best_slag_thrower: heavy hazmat slag-projector trooper with dual glowing back tanks."""
    parts = []
    parts.append(joint("body", "root", [0, 11.4, 0], [0, 0, 0], [
        [S_FRAME, -4.8, -1.8, -3.4, 9.6, 3.8, 6.8],
        [S_ARMOR, -5.4, -1.4, -4.0, 10.8, 3.0, 8.0],
        [S_ORNG,  -4.4, -0.8, -4.3, 8.8, 1.3, 0.8],
    ]))
    parts.append(joint("torso", "body", [0, -1.8, 0], [6, 0, 0], [
        [S_FRAME, -5.8, -11.0, -4.0, 11.6, 11.0, 8.0],
        [S_ARMOR, -6.8, -11.4, -5.0, 13.6, 8.8, 9.6],
        [S_RUST,  -5.4, -10.8, -5.8, 10.8, 5.8, 1.6],
        [S_ORNG,  -7.0, -12.0, -4.6, 14.0, 2.0, 8.6],
        [S_IRON,  -3.2, -5.0, -5.8, 6.4, 3.2, 1.4],
        [S_CORE,  -1.8, -4.2, -6.1, 3.6, 1.5, 0.5],
    ]))
    parts.append(joint("head", "torso", [0, -11.4, -1.4], [-5, 0, 0], [
        [S_ARMOR, -4.0, -5.8, -4.0, 8.0, 5.8, 8.0],
        [S_RUST,  -4.5, -6.5, -4.6, 9.0, 1.8, 8.8],
        [S_DARK,  -3.3, -4.2, -4.5, 6.6, 2.4, 1.0],
        [S_EYE,   -2.7, -3.5, -4.8, 2.1, 1.0, 0.6],
        [S_EYE,    0.6, -3.5, -4.8, 2.1, 1.0, 0.6],
        [S_IRON,  -2.4, -1.6, -5.0, 4.8, 1.6, 1.4],
        [S_ORNG,  -3.2, -1.2, -4.4, 1.2, 1.4, 1.4],
        [S_ORNG,   2.0, -1.2, -4.4, 1.2, 1.4, 1.4],
    ]))
    parts.append(joint("tanks", "torso", [0, -6.2, 4.8], [0, 0, 0], [
        [S_FRAME, -6.4, -5.4, -0.4, 12.8, 10.8, 2.4],
        [S_CORE,  -5.8, -6.6,  1.2, 4.8, 12.0, 4.8],
        [S_IRON,  -6.2, -7.2,  0.8, 5.6, 1.6, 5.6],
        [S_IRON,  -6.2,  4.8,  0.8, 5.6, 1.6, 5.6],
        [S_FRAME, -6.1, -2.6,  0.9, 5.4, 1.0, 5.4],
        [S_FRAME, -6.1,  1.4,  0.9, 5.4, 1.0, 5.4],
        [S_CORE,   1.0, -6.6,  1.2, 4.8, 12.0, 4.8],
        [S_IRON,   0.6, -7.2,  0.8, 5.6, 1.6, 5.6],
        [S_IRON,   0.6,  4.8,  0.8, 5.6, 1.6, 5.6],
        [S_FRAME,  0.7, -2.6,  0.9, 5.4, 1.0, 5.4],
        [S_FRAME,  0.7,  1.4,  0.9, 5.4, 1.0, 5.4],
        [S_ORNG,  -4.4, -8.8,  2.6, 8.8, 1.6, 1.8],
    ]))
    parts.append(joint("arm_r", "torso", [7.8, -9.2, 0], [-18, 0, -4], [
        [S_RUST,  -2.6, -2.6, -3.4, 5.8, 5.6, 6.8],
        [S_ORNG,  -2.2, -2.8, -3.0, 5.0, 0.9, 6.0],
        [S_FRAME, -1.8,  2.4, -1.8, 3.6, 5.4, 3.6],
        [S_ARMOR, -2.4,  6.2, -9.6, 5.0, 4.8, 12.4],
        [S_IRON,  -1.8,  6.8, -17.0, 3.6, 3.6, 7.8],
        [S_FRAME, -2.4,  6.2, -18.4, 4.8, 4.6, 2.2],
        [S_CORE,  -1.6,  7.0, -18.8, 3.2, 3.0, 0.8],
        [S_ORNG,  -1.2, 10.8, -14.2, 2.4, 1.5, 9.2],
        [S_CORE,  -0.7, 11.0, -17.4, 1.4, 1.2, 2.0],
    ]))
    parts.append(joint("arm_l", "torso", [-7.8, -9.2, 0], [-20, 12, 4], [
        [S_ARMOR, -3.2, -2.6, -3.4, 5.8, 5.4, 6.8],
        [S_FRAME, -1.8,  2.4, -1.8, 3.6, 5.4, 3.6],
        [S_ARMOR, -2.4,  6.2, -4.8, 4.4, 4.4, 7.2],
        [S_RUST,  -3.6,  4.4, -8.4, 1.8, 8.2, 8.4],
        [S_ORNG,  -3.8,  7.4, -7.8, 0.6, 2.0, 6.8],
    ]))
    add_biped_legs(parts, hip_x=3.4, hip_y=0.6, thigh_h=5.2, shin_h=5.6, foot_h=2.0, w=4.6, reverse=False)
    return parts


def rig_skylancer() -> list[dict]:
    """猎空 best_skylancer: reverse-jointed bipedal AA walker with twin recoiling flak barrels & radar."""
    parts = []
    parts.append(joint("body", "root", [0, 10.55, 0], [0, 0, 0], [
        [S_FRAME, -5.6, -1.6, -4.2, 11.2, 3.4, 8.4],
        [S_ARMOR, -6.2, -2.2, -4.8, 12.4, 2.2, 9.6],
        [S_IRON,  -4.2, -3.2, -4.2, 8.4, 1.4, 8.4],
    ]))
    parts.append(joint("turret", "body", [0, -3.2, 0], [0, 0, 0], [
        [S_ARMOR, -5.6, -7.8, -5.4, 11.2, 7.8, 11.6],
        [S_RUST,  -4.8, -8.6, -4.8, 9.6, 1.8, 9.6],
        [S_ORNG,  -5.8, -4.4, -5.8, 11.6, 1.4, 2.4],
        [S_DARK,  -3.2, -6.6, -6.0, 6.4, 2.8, 1.2],
        [S_EYE,   -2.6, -5.8, -6.3, 5.2, 1.2, 0.6],
        [S_FRAME, -4.4, -6.8,  5.6, 8.8, 6.2, 3.4],
        [S_CORE,  -2.4, -5.2,  8.6, 4.8, 2.4, 0.8],
    ]))
    parts.append(joint("guns", "turret", [0, -5.0, -3.4], [-22, 0, 0], [
        [S_FRAME, -7.4, -2.0, -3.0, 14.8, 4.0, 5.2],
        [S_ARMOR, -9.0, -2.4, -5.4, 3.6, 4.6, 8.8],
        [S_ARMOR,  5.4, -2.4, -5.4, 3.6, 4.6, 8.8],
    ]))
    # Independent left/right flak barrels for alternating recoil
    for side, tag in ((-1, "l"), (1, "r")):
        bx = -7.2 if side < 0 else 7.2
        parts.append(joint(f"barrel_{tag}", "guns", [bx, -0.3, -5.2], [0, 0, 0], [
            [S_IRON,  -0.9, -0.9, -15.6, 1.8, 1.8, 15.8],
            [S_FRAME, -1.4, -1.4, -9.6,  2.8, 2.8, 4.2],
            [S_ORNG,  -1.5, -1.5, -16.6, 3.0, 3.0, 1.8],
            [S_CORE,  -0.6, -0.6, -16.9, 1.2, 1.2, 0.5],
        ]))
    parts.append(joint("pod", "turret", [-7.2, -8.6, 0.8], [-18, 0, 0], [
        [S_RUST,  -2.8, -3.6, -4.4, 5.6, 6.6, 9.2],
        [S_FRAME, -2.4, -3.0, -4.8, 4.8, 5.4, 1.0],
        [S_EYE,   -1.8, -2.4, -5.2, 1.4, 1.4, 0.9],
        [S_EYE,    0.4, -2.4, -5.2, 1.4, 1.4, 0.9],
        [S_EYE,   -1.8,  0.2, -5.2, 1.4, 1.4, 0.9],
        [S_EYE,    0.4,  0.2, -5.2, 1.4, 1.4, 0.9],
        [S_ORNG,  -3.1, -1.0, -3.0, 0.6, 2.0, 6.2],
    ]))
    parts.append(joint("radar", "turret", [1.6, -8.8, 2.2], [0, 0, 0], [
        [S_IRON,  -1.0, -3.2, -1.0, 2.0, 3.4, 2.0],
        [S_FRAME, -6.2, -6.4, -0.8, 12.4, 3.4, 1.6],
        [S_IRON,  -5.8, -6.0, -1.2, 11.6, 0.8, 0.8],
        [S_IRON,  -5.8, -4.4, -1.2, 11.6, 0.8, 0.8],
        [S_ORNG,  -6.6, -6.8, -1.2, 1.2, 4.2, 2.4],
        [S_ORNG,   5.4, -6.8, -1.2, 1.2, 4.2, 2.4],
        [S_EYE,   -0.6, -7.2, -0.6, 1.2, 1.0, 1.2],
    ]))
    add_biped_legs(parts, hip_x=4.8, hip_y=0.6, thigh_h=5.8, shin_h=6.4, foot_h=2.0, w=4.0, reverse=True, claw_toes=True)
    return parts


def rig_bastion() -> list[dict]:
    """铁壁 best_bastion: heavy siege tower-shield juggernaut with hydraulic ram arm & twin rear pistons."""
    parts = []
    parts.append(joint("body", "root", [0, 10.01, 0], [0, 0, 0], [
        [S_FRAME, -6.2, -2.0, -4.4, 12.4, 4.2, 8.8],
        [S_ARMOR, -7.0, -1.8, -5.0, 14.0, 3.2, 9.6],
        [S_RUST,  -3.0,  0.6, -5.4, 6.0, 3.0, 2.2],
    ]))
    parts.append(joint("torso", "body", [0, -2.0, 0], [4, 0, 0], [
        [S_FRAME, -7.4, -13.2, -5.2, 14.8, 13.2, 10.4],
        [S_ARMOR, -8.4, -13.8, -6.2, 16.8, 10.6, 11.4],
        [S_RUST,  -7.2, -13.2, -6.8, 14.4, 6.2, 1.6],
        [S_ORNG,  -8.6, -14.4, -5.4, 17.2, 1.8, 9.6],
        [S_FRAME, -6.4, -12.0,  5.2, 12.8, 11.0, 2.8],
        [S_CORE,  -3.6, -9.8,   6.8, 7.2, 6.8, 2.2],
        [S_IRON,  -5.8, -11.2,  7.0, 1.6, 9.6, 1.6],
        [S_IRON,   4.2, -11.2,  7.0, 1.6, 9.6, 1.6],
        [S_IRON,  -2.6, -10.8,  8.4, 5.2, 1.2, 1.2],
        [S_ORNG,  -5.6, -4.4,   7.4, 11.2, 1.6, 1.8],
    ]))
    parts.append(joint("head", "torso", [0, -13.8, -1.6], [0, 0, 0], [
        [S_ARMOR, -4.6, -5.8, -4.6, 9.2, 5.8, 9.2],
        [S_RUST,  -5.2, -6.6, -5.2, 10.4, 2.0, 10.2],
        [S_DARK,  -3.8, -4.0, -5.1, 7.6, 2.2, 1.0],
        [S_EYE,   -3.2, -3.4, -5.4, 6.4, 1.0, 0.6],
    ]))
    # Left arm holds heavy composite tower shield angled on the left flank so torso, visor & hammer stay clear
    parts.append(joint("arm_l", "torso", [-10.2, -10.6, -0.4], [-8, -14, 8], [
        [S_RUST,  -3.8, -3.4, -4.2, 6.6, 6.8, 8.4],
        [S_ORNG,  -3.4, -3.8, -3.6, 5.8, 1.0, 7.2],
        [S_FRAME, -2.2,  2.8, -2.2, 4.4, 6.8, 4.4],
        [S_IRON,  -2.6,  8.2, -5.2, 5.2, 4.2, 6.2],
    ]))
    parts.append(joint("shield", "arm_l", [-3.4, 5.6, -4.6], [0, 32, 0], [
        [S_FRAME, -7.8, -11.6, -1.4, 15.6, 25.0, 2.4],
        [S_ARMOR, -8.4, -12.2, -2.4, 16.8, 25.6, 1.8],
        [S_RUST,  -7.2, -11.0, -3.0, 14.4, 7.4, 1.2],
        [S_RUST,  -7.2,   4.0, -3.0, 14.4, 7.8, 1.2],
        [S_ORNG,  -8.0,  -2.6, -3.2, 16.0, 4.0, 1.0],
        [S_DARK,  -3.8,  -8.8, -3.4, 7.6, 2.2, 0.8],
        [S_EYE,   -3.0,  -8.1, -3.6, 6.0, 0.9, 0.6],
        [S_IRON,  -9.0,  -9.8, -2.6, 1.4, 21.0, 2.4],
        [S_IRON,   7.6,  -9.8, -2.6, 1.4, 21.0, 2.4],
        [S_IRON,  -7.0,  12.6, -3.0, 3.8, 2.2, 2.4],
        [S_IRON,   3.2,  12.6, -3.0, 3.8, 2.2, 2.4],
    ]))
    # Right arm: heavy hydraulic piledriver ram / siege puncher projecting forward
    parts.append(joint("arm_r", "torso", [9.8, -10.6, 0], [-18, 0, -4], [
        [S_ARMOR, -2.8, -3.4, -4.2, 6.6, 6.8, 8.4],
        [S_RUST,  -2.4, -3.8, -3.6, 5.8, 1.2, 7.2],
        [S_FRAME, -2.2,  2.8, -2.2, 4.4, 7.0, 4.4],
        [S_ARMOR, -2.8,  8.4, -5.6, 5.8, 5.4, 8.8],
        [S_ORNG,  -3.0,  8.0, -5.2, 6.2, 1.4, 7.6],
    ]))
    parts.append(joint("hammer", "arm_r", [0.1, 11.0, -5.8], [0, 0, 0], [
        [S_IRON,  -2.2, -2.2, -7.8, 4.4, 4.4, 8.2],
        [S_FRAME, -3.0, -3.0, -9.2, 6.0, 6.0, 2.6],
        [S_IRON,  -2.6, -2.6, -10.2, 5.2, 5.2, 1.4],
        [S_CORE,  -1.4, -1.4, -6.2, 2.8, 2.8, 4.0],
    ]))
    # Independent alternating left/right rear hydraulic pistons
    parts.append(joint("piston_l", "torso", [-4.0, -6.5, 7.6], [0, 0, 0], [
        [S_IRON, -0.7, -3.4, -0.7, 1.4, 6.8, 1.4],
    ]))
    parts.append(joint("piston_r", "torso", [4.0, -6.5, 7.6], [0, 0, 0], [
        [S_IRON, -0.7, -3.4, -0.7, 1.4, 6.8, 1.4],
    ]))
    add_biped_legs(parts, hip_x=4.4, hip_y=0.6, thigh_h=5.6, shin_h=6.2, foot_h=2.4, w=5.8, reverse=False)
    return parts


def rig_borer() -> list[dict]:
    """凿岩 best_borer: hunched bull-like breach-driller with reverse-joint legs & helical dual drills."""
    parts = []
    parts.append(joint("body", "root", [0, 10.10, 1.0], [0, 0, 0], [
        [S_FRAME, -6.4, -2.0, -4.4, 12.8, 4.2, 8.8],
        [S_ARMOR, -7.0, -1.6, -5.0, 14.0, 3.0, 9.6],
    ]))
    parts.append(joint("torso", "body", [0, -2.0, 0], [16, 0, 0], [
        [S_FRAME, -7.2, -12.6, -5.0, 14.4, 12.6, 10.4],
        [S_ARMOR, -8.4, -13.2, -6.4, 16.8, 10.0, 12.0],
        [S_ORNG,  -7.8, -14.0, -7.0, 15.6, 3.4, 10.6],
        [S_RUST,  -6.4, -9.8,  -7.4, 12.8, 6.2, 2.2],
        [S_IRON,  -4.6, -5.2,  -7.8, 9.2, 2.8, 1.6],
        [S_CORE,  -2.4, -4.6,  -8.0, 4.8, 1.5, 0.6],
        # Twin angled rear turbo-thruster pods
        [S_ARMOR, -7.8, -12.6,  4.8, 5.8, 9.0, 5.8],
        [S_ARMOR,  2.0, -12.6,  4.8, 5.8, 9.0, 5.8],
        [S_IRON,  -7.0, -11.0,  10.0, 4.2, 4.6, 2.4],
        [S_IRON,   2.8, -11.0,  10.0, 4.2, 4.6, 2.4],
        [S_CORE,  -6.4, -10.4, 12.0, 3.0, 3.4, 1.0],
        [S_CORE,   3.4, -10.4, 12.0, 3.0, 3.4, 1.0],
    ]))
    parts.append(joint("head", "torso", [0, -11.4, -6.4], [-14, 0, 0], [
        [S_ARMOR, -4.4, -4.4, -3.4, 8.8, 5.2, 5.6],
        [S_DARK,  -3.6, -3.2, -3.8, 7.2, 2.2, 0.9],
        [S_EYE,   -3.0, -2.6, -4.1, 6.0, 1.0, 0.6],
        [S_RUST,  -4.8, -5.2, -3.8, 9.6, 1.6, 6.0],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"arm_{tag}", "torso", [side * 9.8, -9.4, -1.0], [-24, 0, side * 5], [
            [S_RUST,  -3.6, -3.6, -4.4, 7.2, 7.0, 8.8],
            [S_ORNG,  -3.2, -4.0, -3.8, 6.4, 1.0, 7.6],
            [S_FRAME, -2.4,  2.6, -2.4, 4.8, 6.0, 4.8],
            [S_FRAME, -2.2, 7.2, -8.0, 4.4, 4.6, 9.2],
        ]))
        parts.append(joint(f"drill_guard_{tag}", f"arm_{tag}", [0,0,0], [0,0,0], [
            [S_ARMOR, -3.4,  6.4, -8.0, 6.8, 6.4, 10.8],
            [S_ORNG,  -3.8,  5.8, -8.4, 7.6, 2.2, 9.0],
            [S_IRON,  -3.6,  8.8, -6.2, 7.2, 1.4, 6.4],
        ]))
        # Multi-stage helical fluted siege drill with glowing molten tip
        parts.append(joint(f"drill_{tag}", f"arm_{tag}", [0, 9.6, -8.4], [0, 0, 0], [
            [S_IRON,  -3.2, -3.2, -3.4, 6.4, 6.4, 3.8],
            [S_RUST,  -3.6, -1.0, -3.0, 7.2, 2.0, 2.4],
            [S_IRON,  -2.4, -2.4, -6.8, 4.8, 4.8, 3.8],
            [S_ORNG,  -1.0, -2.8, -6.2, 2.0, 5.6, 2.4],
            [S_IRON,  -1.7, -1.7, -10.2, 3.4, 3.4, 3.8],
            [S_RUST,  -2.0, -0.7, -9.4, 4.0, 1.4, 2.2],
            [S_IRON,  -1.0, -1.0, -13.0, 2.0, 2.0, 3.2],
            [S_CORE,  -0.6, -0.6, -14.2, 1.2, 1.2, 1.4],
        ]))
    add_biped_legs(parts, hip_x=4.6, hip_y=0.6, thigh_h=5.8, shin_h=6.4, foot_h=2.4, w=5.8, reverse=True, claw_toes=True)
    return parts


def rig_siege_carrier() -> list[dict]:
    """山轰 best_siege_carrier: heavy armored tracked self-propelled howitzer with recoiling cannon & spades."""
    parts = []
    parts.append(joint("body", "root", [0, 17.5, 0], [0, 0, 0], [
        [S_FRAME, -9.0, -3.4, -13.6, 18.0, 6.2, 27.2],
        [S_ARMOR, -9.6, -4.4, -14.4, 19.2, 3.8, 28.0],
        [S_RUST,  -8.4, -4.0, -16.4, 16.8, 3.4, 3.4],
        [S_ORNG,  -7.6, -4.4, -16.8, 15.2, 1.0, 1.4],
        [S_DARK,  -3.4, -3.4, -17.0, 6.8, 1.6, 0.8],
        [S_EYE,   -2.6, -3.0, -17.3, 5.2, 0.8, 0.5],
        [S_IRON,  -7.4, -5.2, -7.4, 14.8, 1.2, 14.8],
        [S_FRAME,  9.4, -4.0, -5.2, 3.0, 4.0, 11.2],
        [S_ORNG,  10.0, -3.4, -4.2, 1.8, 1.6, 2.4],
        [S_ORNG,  10.0, -3.4, -0.8, 1.8, 1.6, 2.4],
        [S_ORNG,  10.0, -3.4,  2.6, 1.8, 1.6, 2.4],
        [S_CORE,  -5.8, -2.6, 13.4, 11.6, 2.2, 0.8],
        [S_IRON,  -6.4, -3.0, 14.0, 12.8, 0.7, 0.6],
        [S_IRON,  -6.4, -1.4, 14.0, 12.8, 0.7, 0.6],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"track_{tag}", "body", [side * 11.4, 1.5, 0], [0, 0, 0], [
            [S_DARK,  -2.8, -2.4, -15.4, 5.6, 7.4, 30.8],
            [S_ARMOR, -3.2, -3.2, -15.0, 6.4, 3.2, 30.0],
            [S_RUST,  -3.5, -2.4, -12.0, 7.0, 1.8, 24.0],
            # 5 distinct road wheels
            [S_IRON,  -3.0,  1.2, -13.2, 6.0, 3.2, 3.2],
            [S_IRON,  -3.0,  1.2,  -7.4, 6.0, 3.2, 3.2],
            [S_IRON,  -3.0,  1.2,  -1.6, 6.0, 3.2, 3.2],
            [S_IRON,  -3.0,  1.2,   4.2, 6.0, 3.2, 3.2],
            [S_IRON,  -3.0,  1.2,  10.0, 6.0, 3.2, 3.2],
        ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"spade_{tag}", "body", [side * 6.6, 0.6, 13.6], [28, 0, 0], [
            [S_IRON, -1.2, -1.2, 0.0, 2.4, 2.4, 7.0],
            [S_RUST, -3.0, -0.4, 5.8, 6.0, 5.8, 1.8],
            [S_ORNG, -2.6,  4.0, 5.6, 5.2, 1.2, 2.2],
        ]))
    parts.append(joint("turret", "body", [0, -5.2, 0.4], [0, 0, 0], [
        [S_FRAME, -7.0, -6.4, -6.6, 14.0, 6.4, 14.2],
        [S_EYE,    4.6, -9.4, -5.0, 2.4, 2.0, 2.8],
        [S_IRON,  -5.8, -13.4, 5.2, 0.7, 6.4, 0.7],
        [S_EYE,   -6.0, -14.0, 5.0, 1.1, 0.9, 1.1],
    ]))
    parts.append(joint("turret_guard", "turret", [0,0,0], [0,0,0], [
        [S_ARMOR, -8.0, -7.6, -7.4, 16.0, 7.0, 15.6],
        [S_RUST,  -8.6, -8.4, -6.2, 2.0, 7.8, 13.4],
        [S_RUST,   6.6, -8.4, -6.2, 2.0, 7.8, 13.4],
        [S_ORNG,  -6.6, -8.0,  6.0, 13.2, 2.0, 3.8],
    ]))
    parts.append(joint("barrel", "turret", [0, -5.2, -3.6], [-32, 0, 0], [
        [S_ARMOR, -3.8, -3.6, -7.2, 7.6, 6.8, 12.0],
        [S_IRON,  -3.6,  1.6, -16.0, 1.8, 1.8, 11.0],
        [S_IRON,   1.8,  1.6, -16.0, 1.8, 1.8, 11.0],
    ]))
    # Sliding recoil tube for authentic artillery recoil kick
    parts.append(joint("recoil_tube", "barrel", [0, 0.0, -6.8], [0, 0, 0], [
        [S_IRON,  -2.5, -2.5, -18.8, 5.0, 5.0, 19.4],
        [S_RUST,  -3.2, -3.2, -8.6,  6.4, 6.4, 6.2],
        [S_FRAME, -3.4, -3.4, -21.6, 6.8, 6.8, 3.4],
        [S_ORNG,  -3.6, -3.6, -20.0, 7.2, 1.4, 1.6],
        [S_CORE,  -2.0, -2.0, -21.8, 4.0, 4.0, 0.6],
    ]))
    return parts


def rig_deluge() -> list[dict]:
    """决堤 best_deluge: towering 6-block war-mech commander with broad fortress shoulders, 6-barrel minigun,
    twin-rail railgun, rotating command radar, and articulated reverse-jointed titan legs (scale 1.75)."""
    parts = []
    parts.append(joint("body", "root", [0, -1.33, 0], [0, 0, 0], [
        [S_FRAME, -7.2, -3.2, -4.6, 14.4, 5.8, 9.2],
        [S_ARMOR, -8.2, -2.4, -5.4, 16.4, 3.8, 10.8],
        [S_RUST,  -3.6,  0.4, -6.0, 7.2, 4.4, 3.2],
        [S_ORNG,  -2.6,  1.4, -6.3, 5.2, 1.1, 0.8],
        [S_IRON,  -8.4, -0.6, -1.8, 16.8, 2.6, 3.6],
    ]))
    parts.append(joint("hull", "body", [0, -3.2, 0], [0, 0, 0], [
        [S_FRAME, -9.2, -14.4, -5.6, 18.4, 14.4, 11.4],
        [S_ARMOR, -10.4, -14.6, -6.2, 20.8, 10.2, 12.2],
        [S_ARMOR, -6.8, -5.0,  -4.8, 13.6, 5.0, 9.6],
        [S_IRON,  -7.8, -5.8,  -5.2, 2.2, 5.0, 2.2],
        [S_IRON,   5.6, -5.8,  -5.2, 2.2, 5.0, 2.2],
        [S_ORNG,  -9.6, -15.2, -5.8, 19.2, 1.6, 10.6],
        # Heavy rear twin-reactor thruster housing
        [S_FRAME, -8.0, -13.4,  5.6, 16.0, 12.4, 4.4],
        [S_RUST,  -7.2, -12.6,  9.2, 5.8, 9.0, 1.8],
        [S_RUST,   1.4, -12.6,  9.2, 5.8, 9.0, 1.8],
        [S_CORE,  -6.2, -11.4, 10.6, 3.8, 6.6, 0.8],
        [S_CORE,   2.4, -11.4, 10.6, 3.8, 6.6, 0.8],
    ]))
    parts.append(joint("core", "hull", [0, -9.2, -6.4], [0, 0, 45], [
        [S_FRAME, -3.5, -3.5, -0.9, 7.0, 7.0, 1.8],
        [S_IRON,  -2.9, -2.9, -1.3, 5.8, 5.8, 1.1],
        [S_CORE,  -2.2, -2.2, -1.7, 4.4, 4.4, 1.1],
        [S_EYE,   -1.1, -1.1, -2.0, 2.2, 2.2, 0.7],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"armor_chest_{tag}", "hull", [side * 6.4, -9.4, -6.6], [8, side * -14, 0], [
            [S_RUST, -3.6, -4.4, -1.3, 7.2, 8.8, 2.4],
            [S_ORNG, -3.0, -3.4, -1.7, 6.0, 1.8, 0.9],
            [S_IRON, -3.2,  2.4, -1.6, 6.4, 1.3, 0.9],
        ]))
    parts.append(joint("head", "hull", [0, -14.8, -1.6], [0, 0, 0], [
        [S_ARMOR, -4.8, -5.0, -4.6, 9.6, 5.0, 9.0],
        [S_RUST,  -5.4, -5.8, -5.2, 10.8, 1.8, 10.0],
        [S_DARK,  -4.2, -3.6, -5.0, 8.4, 2.2, 1.0],
        [S_EYE,   -3.8, -3.0, -5.3, 7.6, 1.0, 0.6],
        [S_IRON,  -5.6, -8.4,  0.4, 0.9, 5.0, 1.3],
        [S_IRON,   4.7, -8.4,  0.4, 0.9, 5.0, 1.3],
        [S_EYE,   -0.9, -6.4, -4.8, 1.8, 0.9, 0.9],
    ]))
    parts.append(joint("command_array", "hull", [0, -14.6, 6.8], [-8, 0, 0], [
        [S_FRAME, -5.6, -4.6, -1.6, 11.2, 5.8, 3.6],
        [S_ARMOR, -5.0, -5.2, -1.2, 10.0, 2.4, 2.8],
        [S_IRON,  -6.2, -11.8, -0.6, 1.5, 10.4, 2.0],
        [S_IRON,   4.7, -11.8, -0.6, 1.5, 10.4, 2.0],
        [S_ORNG,  -6.6, -10.4, -1.0, 2.4, 2.4, 2.8],
        [S_ORNG,   4.2, -10.4, -1.0, 2.4, 2.4, 2.8],
        [S_IRON,  -0.4, -14.8, 0.4, 0.8, 6.0, 0.8],
        [S_EYE,   -0.8, -15.4, 0.0, 1.6, 1.1, 1.6],
    ]))
    # Rotating tactical command radar on top of back tower
    parts.append(joint("cmd_radar", "command_array", [0, -9.2, 0.2], [0, 0, 0], [
        [S_ARMOR, -3.4, -2.2, -0.6, 6.8, 4.4, 1.2],
        [S_IRON,  -3.8, -1.8, -1.0, 7.6, 0.9, 0.8],
        [S_EYE,   -1.4, -1.0, -1.0, 2.8, 2.0, 0.8],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"pod_{tag}", "hull", [side * 10.4, -15.2, 1.0], [-12, 0, side * 8], [
            [S_FRAME, -3.1, -4.2, -4.4, 6.2, 5.0, 8.0],
            [S_FRAME, -3.4, -4.2, -5.0, 6.8, 4.8, 0.9],
            [S_EYE,   -2.6, -3.4, -5.4, 1.3, 1.3, 0.8],
            [S_EYE,   -0.6, -3.4, -5.4, 1.3, 1.3, 0.8],
            [S_EYE,    1.4, -3.4, -5.4, 1.3, 1.3, 0.8],
            [S_ORNG,  -2.6, -1.2, -5.4, 1.3, 1.3, 0.8],
            [S_ORNG,  -0.6, -1.2, -5.4, 1.3, 1.3, 0.8],
            [S_ORNG,   1.4, -1.2, -5.4, 1.3, 1.3, 0.8],
        ]))
        parts.append(joint(f"pod_guard_{tag}", f"pod_{tag}", [0,0,0], [0,0,0], [
            [S_ARMOR, -3.8, -4.8, -4.6, 7.6, 6.2, 9.2],
            [S_RUST,  -4.0, -5.4, -4.0, 8.0, 1.4, 8.0],
        ]))
    # Massive left heavy gatling arm
    parts.append(joint("arm_l", "hull", [-13.0, -11.2, 0], [-14, 0, 8], [
        [S_FRAME, -3.2, -3.2, -3.4, 6.4, 10.0, 6.8],
        [S_ARMOR, -4.4, -4.4, -4.6, 8.8, 7.4, 9.2],
        [S_RUST,  -5.0, -5.0, -4.4, 9.4, 2.4, 8.8],
        [S_ORNG,  -5.2, -2.0, -4.0, 1.4, 4.8, 7.8],
        [S_ARMOR, -3.6,  6.4, -8.4, 7.2, 6.6, 12.2],
        [S_RUST,  -5.0,  7.6, -4.0, 2.6, 5.6, 6.8],
        [S_ORNG,  -3.8,  6.2, -7.8, 7.6, 1.3, 9.2],
    ]))
    parts.append(joint("minigun", "arm_l", [0, 9.8, -8.8], [0, 0, 0], [
        [S_IRON,  -2.2, -2.2, -14.2, 1.4, 1.4, 14.6],
        [S_IRON,   0.8, -2.2, -14.2, 1.4, 1.4, 14.6],
        [S_IRON,  -2.2,  0.8, -14.2, 1.4, 1.4, 14.6],
        [S_IRON,   0.8,  0.8, -14.2, 1.4, 1.4, 14.6],
        [S_IRON,  -0.7, -2.6, -14.2, 1.4, 1.4, 14.6],
        [S_IRON,  -0.7,  1.2, -14.2, 1.4, 1.4, 14.6],
        [S_FRAME, -2.8, -2.8,  -5.0, 5.6, 5.6, 2.0],
        [S_FRAME, -2.8, -2.8, -11.6, 5.6, 5.6, 2.0],
        [S_CORE,  -0.8, -0.8, -13.0, 1.6, 1.6, 9.4],
    ]))
    # Massive right heavy twin-rail electromagnetic cannon arm
    parts.append(joint("arm_r", "hull", [13.0, -11.2, 0], [-16, 0, -8], [
        [S_FRAME, -3.2, -3.2, -3.4, 6.4, 10.0, 6.8],
        [S_ARMOR, -4.4, -4.4, -4.6, 8.8, 7.4, 9.2],
        [S_RUST,  -4.4, -5.0, -4.4, 9.4, 2.4, 8.8],
        [S_ORNG,   3.8, -2.0, -4.0, 1.4, 4.8, 7.8],
        [S_ARMOR, -3.4,  6.0, -10.4, 6.8, 6.8, 14.6],
    ]))
    parts.append(joint("railgun", "arm_r", [0, 9.0, -10.4], [0, 0, 0], [
        [S_IRON,  -3.2, -3.0, -16.8, 2.0, 5.8, 17.6],
        [S_IRON,   1.2, -3.0, -16.8, 2.0, 5.8, 17.6],
        [S_CORE,  -1.2, -1.4, -16.0, 2.4, 2.8, 16.4],
        [S_RUST,  -3.8, -3.6,  -5.6, 7.6, 1.8, 4.4],
        [S_RUST,  -3.8, -3.6, -12.4, 7.6, 1.8, 3.8],
        [S_ORNG,  -3.6,  2.4, -10.8, 7.2, 1.6, 10.2],
        [S_EYE,   -1.0, -1.0, -17.2, 2.0, 2.0, 0.9],
    ]))
    for side, tag in ((-1, "l"), (1, "r")):
        parts.append(joint(f"thigh_{tag}", "body", [side * 6.0, 1.5, 0], [-14, 0, side * 4], [
            [S_FRAME, -3.0, -1.5, -3.0, 6.0, 11.5, 6.0],
            [S_ARMOR, -3.8,  0.5, -4.0, 7.6, 7.8, 7.0],
            [S_RUST,  -3.2,  1.2, -4.6, 6.4, 5.6, 1.5],
            [S_IRON,  side * 2.6 - 0.8, 2.0, -1.8, 1.6, 7.2, 3.4],
        ]))
        parts.append(joint(f"shin_{tag}", f"thigh_{tag}", [0, 10.0, -1.0], [28, 0, 0], [
            [S_FRAME, -2.8, -1.5, -2.6, 5.6, 12.5, 5.6],
            [S_ARMOR, -3.6,  2.2, -4.0, 7.2, 8.8, 6.2],
            [S_ORNG,  -3.2, -1.2, -4.0, 6.4, 3.2, 2.4],
            [S_RUST,  -2.8,  3.8, -4.6, 5.6, 5.4, 1.5],
            [S_IRON,  -2.0,  2.0,  2.4, 4.0, 8.8, 2.2],
        ]))
        parts.append(joint(f"foot_{tag}", f"shin_{tag}", [0, 11.5, 1.0], [-14, 0, 0], [
            [S_FRAME, -3.6, -1.0, -3.6, 7.2, 4.0, 7.6],
            [S_ARMOR, -4.4,  0.6, -5.8, 8.8, 2.6, 11.2],
            [S_IRON,  -4.2,  1.2, -8.4, 3.4, 2.0, 4.0],
            [S_IRON,   0.8,  1.2, -8.4, 3.4, 2.0, 4.0],
            [S_RUST,  -3.0,  1.0,  4.2, 6.0, 2.0, 3.8],
        ]))
    return parts


UNITS: list[dict] = [
    {"id": "best_saw_spider",    "zh": "锯蛛", "en": "Saw Spider",    "scale": 1.00, "w": 0.90, "h": 0.65, "rig": rig_saw_spider,    "cam": (-34, 18), "tier": 1},
    {"id": "best_thunder_mine",  "zh": "鸣雷", "en": "Thunder Mine",  "scale": 1.00, "w": 0.80, "h": 0.80, "rig": rig_thunder_mine,  "cam": (-30, 18), "tier": 1},
    {"id": "best_recon_wing",    "zh": "巡翼", "en": "Recon Wing",    "scale": 1.00, "w": 0.95, "h": 0.65, "rig": rig_recon_wing,    "cam": (-32, 22), "tier": 1},
    {"id": "best_rivet_guard",   "zh": "铆骑", "en": "Rivet Guard",   "scale": 1.00, "w": 0.95, "h": 1.95, "rig": rig_rivet_guard,   "cam": (40,  12), "tier": 2},
    {"id": "best_slag_thrower",  "zh": "熔渣", "en": "Slag Thrower",  "scale": 1.00, "w": 1.15, "h": 2.05, "rig": rig_slag_thrower,  "cam": (44,  14), "tier": 2},
    {"id": "best_skylancer",     "zh": "猎空", "en": "Skylancer",     "scale": 1.00, "w": 1.20, "h": 2.15, "rig": rig_skylancer,     "cam": (46,  14), "tier": 2},
    {"id": "best_bastion",       "zh": "铁壁", "en": "Bastion",       "scale": 1.15, "w": 1.75, "h": 2.55, "rig": rig_bastion,       "cam": (36,  14), "tier": 3},
    {"id": "best_borer",         "zh": "凿岩", "en": "Borer",         "scale": 1.18, "w": 1.85, "h": 2.65, "rig": rig_borer,         "cam": (-34, 16), "tier": 3},
    {"id": "best_siege_carrier", "zh": "山轰", "en": "Siege Carrier", "scale": 1.15, "w": 2.10, "h": 1.85, "rig": rig_siege_carrier, "cam": (44,  18), "tier": 3},
    {"id": "best_deluge",        "zh": "决堤", "en": "Deluge",        "scale": 1.75, "w": 3.40, "h": 5.80, "rig": rig_deluge,        "cam": (36,  12), "tier": 4},
]


# ---------------------------------------------------------------------------
# 3. Per-Pixel Z-Buffered 3D Orthographic Rasterizer + Crisp Pixel-Art Icon Renderer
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
    (76, 86, 96),     # 0 slate gunmetal armor
    (194, 204, 212),  # 1 bright machined steel / blades / hydraulics
    (40, 46, 54),     # 2 charcoal frame
    (176, 60, 48),    # 3 weathered rust-crimson armor
    (238, 132, 38),   # 4 industrial amber-orange hazard accent
    (255, 148, 34),   # 5 glowing molten core [EMISSIVE]
    (30, 35, 44),     # 6 dark visor / rubber treads
    (255, 46, 42),    # 7 glowing crimson scanner eye [EMISSIVE]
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


def raster_tri(buf: bytearray, zbuf: list[float], ebuf: bytearray | None, size: int,
               p0: tuple[float, float, float], p1: tuple[float, float, float], p2: tuple[float, float, float],
               col: tuple[int, int, int, int], emissive_flag: int) -> None:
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
                if ebuf is not None:
                    ebuf[idx] = emissive_flag


def render_rig(rig: list[dict], size: int, yaw_deg: float, pitch_deg: float,
               bg=(26, 30, 36, 255), margin: float = 0.86,
               track_emissive: bool = False, palette: dict[int, tuple[int, int, int]] | None = None):
    pal = STRIPE_RGB if palette is None else palette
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

    light = (0.40, 0.74, 0.58)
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
        r, g, b = pal[st]
        ndotl = max(0.0, cn[0]*light[0] + cn[1]*light[1] + cn[2]*light[2])
        if st in EMISSIVE:
            shade = 0.98 + 0.08 * ndotl
        else:
            shade = 0.44 + 0.72 * ndotl + (0.10 if cn[1] > 0.5 else 0.0)
        col = (clamp(int(r * shade)), clamp(int(g * shade)), clamp(int(b * shade)), 255)
        vis.append((cp, col, st))

    span = max(max(px_all) - min(px_all), max(py_all) - min(py_all), 1.0)
    midx = (max(px_all) + min(px_all)) * 0.5
    midy = (max(py_all) + min(py_all)) * 0.5
    scale = (size * margin) / span

    img = Canvas(size, size, bg)
    zbuf = [-1e9] * (size * size)
    ebuf = bytearray(size * size) if track_emissive else None
    for cp, col, st in vis:
        pts = [((v[0] - midx) * scale + size * 0.5, size * 0.5 - (v[1] - midy) * scale, v[2]) for v in cp]
        ef = 2 if st == 7 else (1 if st == 5 else 0)
        raster_tri(img.data, zbuf, ebuf, size, pts[0], pts[1], pts[2], col, ef)
        raster_tri(img.data, zbuf, ebuf, size, pts[0], pts[2], pts[3], col, ef)
    return (img, ebuf) if track_emissive else img


def render_summon_icon(unit: dict, rig: list[dict],
                       palette: dict[int, tuple[int, int, int]] | None = None,
                       emissive_hi_rgb: tuple[int, int, int] = (255, 58, 52),
                       prefer_cyan_emissive: bool = False) -> Canvas:
    """Create a razor-sharp 32x32 pixel-art summon icon with vivid emissives, full frame fill, and ZERO corner clutter."""
    yaw, pitch = unit["cam"]
    hi_size = 160
    hi, ebuf = render_rig(rig, hi_size, yaw, pitch, bg=(0, 0, 0, 0), margin=0.90,
                          track_emissive=True, palette=palette)
    x0, y0, x1, y1 = hi.bbox()
    cw, ch = x1 - x0, y1 - y0
    # Fill 29x29 inside 32x32 leaving a crisp 1px outline + 1px margin all around
    fit = 29
    if cw >= ch:
        nw = fit
        nh = max(1, round(ch * fit / cw))
    else:
        nh = fit
        nw = max(1, round(cw * fit / ch))

    sprite = Canvas(32, 32, (0, 0, 0, 0))
    ox = (32 - nw) // 2
    oy = (32 - nh) // 2
    sx_step = cw / nw
    sy_step = ch / nh

    for y in range(nh):
        sy0 = y0 + int(y * sy_step)
        sy1 = min(y1, y0 + max(int(y * sy_step) + 1, int(math.ceil((y + 1) * sy_step))))
        for x in range(nw):
            sx0 = x0 + int(x * sx_step)
            sx1 = min(x1, x0 + max(int(x * sx_step) + 1, int(math.ceil((x + 1) * sx_step))))
            ar = ag = ab = aa = cnt = 0
            er = eg = eb = ecnt = 0
            eye_hits = 0
            cyan_hits = 0
            for py in range(sy0, sy1):
                row = py * hi_size
                for px in range(sx0, sx1):
                    r, g, b, a = hi.get(px, py)
                    cnt += 1
                    if a > 0:
                        ar += r; ag += g; ab += b; aa += a
                        ef = ebuf[row + px]
                        if ef > 0:
                            er += r; eg += g; eb += b; ecnt += 1
                            if ef == 2:
                                eye_hits += 1
                            elif ef == 1:
                                cyan_hits += 1
            if aa * 2 >= cnt * 210:  # crisp silhouette threshold
                if prefer_cyan_emissive:
                    if cyan_hits > 0 and (cyan_hits * 4 >= cnt or (cyan_hits >= 2 and cyan_hits >= eye_hits)):
                        r, g, b = (92, 248, 246)
                    elif eye_hits > 0 and eye_hits * 5 >= cnt * 2:
                        r, g, b = emissive_hi_rgb
                    else:
                        n_on = aa // 255
                        r, g, b = ar // max(1, n_on), ag // max(1, n_on), ab // max(1, n_on)
                        r = clamp(int((r - 96) * 1.24 + 104))
                        g = clamp(int((g - 96) * 1.24 + 104))
                        b = clamp(int((b - 96) * 1.24 + 104))
                elif eye_hits > 0 and (eye_hits * 4 >= cnt or eye_hits >= 2):
                    # Preserve razor-sharp glowing primary emissive optics/lamps even at 1px scale
                    r, g, b = emissive_hi_rgb
                elif ecnt > 0 and ecnt * 3 >= cnt:
                    r, g, b = clamp(er // ecnt + 12), clamp(eg // ecnt + 12), clamp(eb // ecnt + 6)
                else:
                    n_on = aa // 255
                    r, g, b = ar // max(1, n_on), ag // max(1, n_on), ab // max(1, n_on)
                    # Crisp industrial contrast & punch without muddying dark steel
                    r = clamp(int((r - 96) * 1.24 + 104))
                    g = clamp(int((g - 96) * 1.24 + 104))
                    b = clamp(int((b - 96) * 1.24 + 104))
                sprite.put(ox + x, oy + y, (r, g, b, 255))

    # Crisp 1px dark industrial ink outline (#11161E) around clean silhouette (no corner badges!)
    out = Canvas(32, 32, (0, 0, 0, 0))
    ink = (17, 22, 30, 255)
    for y in range(32):
        for x in range(32):
            c = sprite.get(x, y)
            if c[3] > 0:
                out.put(x, y, c)
            else:
                # 4-connected + selective diagonal outline for clean Minecraft pixel silhouette
                for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < 32 and 0 <= ny < 32 and sprite.get(nx, ny)[3] > 0:
                        out.put(x, y, ink)
                        break

    return out


def build_contact_sheets(rigs: dict[str, list[dict]], icons: dict[str, Canvas], out_dir: Path) -> None:
    out_dir.mkdir(parents=True, exist_ok=True)

    # 1. 3D Multi-angle preview sheet (5 cols x 4 rows: front-3/4 + rear-3/4)
    cell = 180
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
        draw_text(isheet, x0 + 12, y0 + 6, f"{short}", (24, 24, 28, 255))
    isheet.save_png(out_dir / "legion_icons_preview.png")


FURNACE_WARDEN_PALETTE = {
    0: (48, 79, 86),     # slate-blue steel armor
    1: (194, 201, 181),  # pale industrial trim plates
    2: (37, 45, 50),     # dark gunmetal frame
    3: (152, 111, 65),   # weathered brass/bronze accents
    4: (220, 98, 36),    # safety orange trim
    5: (93, 243, 241),   # emissive cyan reactor & bridge visor
    6: (32, 76, 95),     # dark navy visor housing
    7: (254, 169, 49),   # emissive amber-gold lamps & muzzle
}


def generate_furnace_warden_icon(preview_dir: Path | None = None) -> None:
    """Render a matching 32x32 pixel-art summon icon for Furnace Warden (镇炉) from rigs/furnace_warden.json."""
    warden_rig_path = RIGS / "furnace_warden.json"
    if not warden_rig_path.exists():
        return
    raw_rig = json.loads(warden_rig_path.read_text(encoding="utf-8"))
    # Hide combat-only FX nodes (charge/breach) that are hidden in neutral pose
    rig = [j for j in raw_rig if j.get("name") not in ("charge", "breach")]
    spec = {"id": "furnace_warden", "cam": (34, 14)}
    icon = render_summon_icon(spec, rig, palette=FURNACE_WARDEN_PALETTE,
                              emissive_hi_rgb=(255, 178, 54), prefer_cyan_emissive=True)
    egg_id = "furnace_warden_spawn_egg"
    icon.save_png(ITEM_TEX / f"{egg_id}.png")
    model = {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": f"starfall_blueprint:item/{egg_id}"},
    }
    (ITEM_MODELS / f"{egg_id}.json").write_text(json.dumps(model, indent=2) + "\n", encoding="utf-8")
    print("  furnace_warden       (镇炉) | summon icon regenerated from rigs/furnace_warden.json")

    if preview_dir is not None:
        preview_dir.mkdir(parents=True, exist_ok=True)
        card = Canvas(360, 196, (198, 198, 198, 255))
        front = render_rig(rig, 164, 34, 14, bg=(26, 31, 37, 255), margin=0.86, palette=FURNACE_WARDEN_PALETTE)
        card.paste(front, 12, 22, alpha_blend=False)
        card.rect(198, 22, 345, 169, (139, 139, 139, 255))
        card.box_outline(198, 22, 345, 169, (55, 55, 55, 255), 2)
        card.paste(icon.resize_nearest(128, 128), 208, 32, alpha_blend=True)
        draw_text(card, 12, 8, "FURNACE_WARDEN 3D", (24, 24, 28, 255))
        draw_text(card, 198, 8, "SUMMON ICON 32X32", (24, 24, 28, 255))
        card.save_png(preview_dir / "furnace_warden_preview.png")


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

    generate_furnace_warden_icon(args.preview_dir)
    if args.preview_dir:
        build_contact_sheets(rigs, icons, args.preview_dir)
        print(f"Preview sheets written to {args.preview_dir}")
    print(f"Generated textures, {len(UNITS)} rigs, and {len(UNITS) + 1} summon icons.")


if __name__ == "__main__":
    main()
