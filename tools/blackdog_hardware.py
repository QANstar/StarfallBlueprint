"""Shared 128px suit atlas and the Nightfall twin-rail controller."""
import json
from pathlib import Path
from PIL import Image, ImageDraw


def hardware(assets):
    # 32-pixel material swatches. Keep the top row compatible with the drone mesh.
    atlas = Image.new("RGBA", (128, 128), "#161a22")
    pen = ImageDraw.Draw(atlas)
    for row, colors in enumerate([
        ("#20242e", "#393f4b", "#fc364f", "#566172"),
        ("#090f17", "#798594", "#ff877b", "#63172a"),
        ("#1e2430", "#10141c", "#ac243c", "#3b4450"),
        ("#141920", "#535b66", "#eceff4", "#ab8d69")
    ]):
        for column, color in enumerate(colors):
            x, y = column*32, row*32
            pen.rectangle((x, y, x+31, y+31), fill=color)
            if row == 0:
                edge = ("#343a45", "#444c58", "#ff6a70", "#66707b")[column]
                pen.line((x, y, x+31, y), fill=edge)
                for k in range(4, 32, 8):
                    pen.line((x+k, y+k, x+k+3, y+k), fill=edge)
    atlas.save(assets / "textures/models/armor/blackdog_exosuit.png")

    elements = []
    def box(a, b, material, bevel=0):
        part = {"from": a, "to": b, "faces": {
            side: {"texture": "#"+material, "uv": [0, 0, 16, 16]}
            for side in ("up", "down", "north", "south", "east", "west")}}
        if bevel:
            part["rotation"] = {"axis": "x", "angle": bevel,
                                "origin": [(a[i]+b[i])/2 for i in range(3)]}
        elements.append(part)

    # Recessed central aperture, insulated grip, trigger and a floating rear sight.
    box([5.55, 7, 2], [10.45, 10.5, 13.4], "body")
    box([6.35, 7.7, -1.8], [9.65, 9.95, 4], "grip")
    box([7.05, 8.15, -1.88], [8.95, 9.45, -1.8], "red")
    box([6.5, 1.55, 9.4], [9.5, 7.8, 12.5], "grip", -22.5)
    box([6.25, 1.15, 10.1], [9.75, 2.2, 13.5], "trim")
    box([7.5, 5.55, 7.6], [8.5, 7.2, 8.2], "red", 22.5)
    box([7, 4.7, 6.1], [9, 5.15, 10.5], "body")
    box([7, 4.65, 5.6], [9, 7.25, 6.15], "trim", -22.5)
    box([6.3, 10.4, 5], [9.7, 11.1, 12.9], "trim")
    box([6.7, 11, 5.4], [9.3, 11.8, 8.9], "body")
    box([7.35, 10.75, 9], [8.65, 11.3, 12.98], "red")
    box([6, 12.45, 9.7], [10, 12.85, 10.7], "trim")
    for s in (-1, 1):
        def rail(offset, y, z, w, h, d, mat, angle=0):
            x = 8+s*offset-w/2
            box([round(x, 3), y, z], [round(x+w, 3), round(y+h, 3), round(z+d, 3)], mat, angle)
        rail(1.7, 11, 9.7, .55, 1.5, 1, "body")
        rail(2.65, 7.5, -3.5, 1.8, 2.6, 12.4, "body")
        rail(2.65, 7.1, -3.65, 2.05, .55, 9.4, "trim")
        rail(2.65, 10, -3.7, 2.05, .6, 7.6, "trim")
        rail(2.65, 7.9, -3.6, 1.2, 1.75, .3, "grip")
        rail(2.65, 8.2, -3.7, .55, 1.1, .2, "red")
        rail(3.58, 8.7, -3, .12, .37, 6.2, "red")
        rail(3.05, 7.1, 4, 1.6, 3.8, 6.5, "body")
        rail(2.95, 7.5, 10, 1.15, 3, 2.8, "trim", 22.5)
        for i in range(3):
            rail(3.9, 8.1, 5.1+i*1.52, .2, 1.85, .56, "red" if i == 2 else "trim", -22.5)
    path = assets / "models/item/blackdog_fire_control_held.json"
    model = json.loads(path.read_text(encoding="utf-8"))
    model["elements"] = elements
    path.write_text(json.dumps(model, indent=2)+"\n", encoding="utf-8")


if __name__ == "__main__":
    hardware(Path(__file__).resolve().parents[1] / "src/main/resources/assets/starfall_blueprint")
