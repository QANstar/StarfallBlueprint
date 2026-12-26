"""Rebake from run_prepared_client.ps1 -InventoryCheck: python tools/inventory_entities.py <inventory-0.png>."""
from pathlib import Path
import sys
from PIL import Image, ImageDraw, ImageFilter, ImageEnhance, ImageChops

ATLAS = Path(__file__).with_name("inventory_entities.png")
KEYS = ("blackdog_armor_head", "blackdog_armor_chest", "blackdog_armor_legs", "blackdog_armor_feet",
        "head", "chest", "hands", "shoulders", "core", "best_mech", "best_combat_mech",
        "best_universal_mech", "best_industrial_mech", "hj_fighter")
PARTS = {"legs": "blackdog_armor_legs", "feet": "blackdog_armor_feet"}
TIERS = {"basic": 1, "reinforced": 2, "elite": 3, "compressed": 2, "reactor": 3}


def bake(source):
    sheet = Image.open(source).convert("RGB")
    w, h = sheet.width // 5, sheet.height // 3
    atlas = Image.new("RGBA", (160, 96))
    for i, key in enumerate(KEYS):
        x, y = i % 5, i // 5
        crop = sheet.crop((x*w, y*h, (x+1)*w, (y+1)*h))
        delta = ImageChops.difference(crop, Image.new("RGB", crop.size, "#ff00ff"))
        mask = delta.convert("L").point(lambda c: 255 if c > 10 else 0)
        bounds = mask.getbbox()
        if not bounds or min(bounds[:2]) <= 0 or bounds[2] >= w or bounds[3] >= h:
            raise ValueError(f"Missing or clipped capture: {key}")
        # Compress the dark exosuit's lighting range; keep the actual red emissive strips.
        if i < 9:
            crop = crop.point(lambda c: min(255, max(0, (c-9)*4+19)))
        else:
            crop = ImageEnhance.Brightness(crop).enhance(1.44 if i != 13 else 1.12)
        crop.putalpha(mask)
        crop = crop.crop(bounds)
        if i == 13:
            crop = crop.rotate(180)
        crop.thumbnail((30, 30), Image.Resampling.LANCZOS)
        crop.putalpha(crop.getchannel("A").point(lambda a: 255 if a >= 112 else 0))
        icon = Image.new("RGBA", (32, 32))
        icon.paste(crop, ((32-crop.width)//2, (32-crop.height)//2))
        outline = Image.new("RGBA", (32, 32), "#161b23")
        outline.putalpha(icon.getchannel("A").filter(ImageFilter.MaxFilter(3)))
        outline.alpha_composite(icon)
        atlas.paste(outline, (x*32, y*32))
    atlas.save(ATLAS)


def sprite(key, atlas):
    if not key.startswith(("blackdog_", "best_", "hj_")):
        return None
    part = key.removesuffix("_loaded").replace("hj_creative_fighter", "hj_fighter")
    tier = 0
    if key.startswith("blackdog_") and key.rsplit("_", 1)[-1] in TIERS:
        _, part, level = key.split("_")
        part = PARTS.get(part, part)
        tier = TIERS[level]
    if part not in KEYS:
        return None
    i = KEYS.index(part)
    x, y = i % 5 * 32, i // 5 * 32
    icon = atlas.crop((x, y, x+32, y+32))
    pen = ImageDraw.Draw(icon)
    if tier:
        for bar in range(tier):
            u = 1 + bar*5
            pen.polygon((u, 6, u+2, 0, u+6, 0, u+4, 6), fill="#161b23")
            pen.line((u+2, 5, u+4, 1), fill=("", "#bac6ce", "#85cbd8", "#ffbe52")[tier], width=2)
    if key.endswith("_loaded") or "creative" in key:
        pen.line((1, 26, 5, 30, 12, 23), fill="#132027", width=5)
        pen.line((1, 26, 5, 30, 12, 23), fill="#ffe081", width=2)
    return icon


if __name__ == "__main__":
    bake(sys.argv[1])
