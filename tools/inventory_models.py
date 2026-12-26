"""Fit actual block/weapon models to the 16-unit GUI slot without changing held poses."""
import json
from copy import deepcopy
from itertools import product
from math import cos, sin, radians
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MODELS = ROOT / "src/main/resources/assets/starfall_blueprint/models"
PREFIX = "starfall_blueprint:"
CONDUITS = {"cable", "super_bus", "hv_line", "item_duct", "pipe", "industrial_pipe",
            "phase_pipe", "pressure_pipe", "fluid_valve", "item_extractor", "busjoint"}
ANGLES = {
    "blackdog_fire_control": (18, 115, -18),
    "blackdog_katana": (0, -14, -45),
    "excalibur_pro": (0, -14, -45),
    "flashfang_dagger": (0, -18, -39),
    "white_devil_trial": (0, -18, -18),
    "hj_cluster_missile": (20, 35, -38),
}


def rotate(x, y, z, angles):
    # ItemTransform uses rotationXYZ; the rightmost rotation acts first.
    a, b, c = map(radians, angles)
    x, y = x*cos(c)-y*sin(c), x*sin(c)+y*cos(c)
    x, z = x*cos(b)+z*sin(b), z*cos(b)-x*sin(b)
    return x, y*cos(a)-z*sin(a)


def fit(elements, angles):
    points = [rotate(x-8, y-8, z-8, angles)
              for element in elements
              for x, y, z in product(*zip(element["from"], element["to"]))]
    spans = [(min(axis), max(axis)) for axis in zip(*points)]
    scale = round(15 / max(hi-lo for lo, hi in spans), 4)
    offset = [round(-(lo+hi)*scale/2, 3) for lo, hi in spans]
    return {"rotation": list(angles), "translation": offset + [0], "scale": [scale]*3}


def geometry(model):
    while not model.get("elements"):
        parent = model.get("parent", "")
        if not parent.startswith(PREFIX):
            return None  # Vanilla cube/orientable models already have a GUI pose.
        model = json.loads((MODELS / (parent[len(PREFIX):] + ".json")).read_bytes())
    return model["elements"]


def blade_pose(elements):
    gui = fit(elements, ANGLES["blackdog_katana"])
    gui["scale"][0] = round(gui["scale"][0] * 1.5, 4)
    return gui


def sample_top(key, model):
    material = key.removeprefix("resonance_base_")
    material = {"basalt": "basalt_top", "ancient_debris": "ancient_debris_top",
                "amethyst_cluster": "amethyst_block", "phase_matrix_meteor": "ore_meteor_phase",
                "phase_matrix_borate": "borate_ore", "phase_matrix_rutile": "rutile_ore"}.get(material, material)
    source = PREFIX if (MODELS / "block" / (material + ".json")).exists() else "minecraft:"
    side = PREFIX + "block/" + key
    gui = {"parent": "minecraft:block/cube_bottom_top",
           "textures": {"bottom": side, "side": side, "top": source + "block/" + material},
           "display": {"gui": fit([{"from":[0]*3, "to":[16]*3}], (39, 217, 0))}}
    return {"loader": "neoforge:separate_transforms", "base": model.get("base", model),
            "perspectives": {"gui": gui}}


def install():
    count = 0
    for file in sorted((MODELS / "item").glob("*.json")):
        key = file.stem
        original = json.loads(file.read_bytes())
        model = deepcopy(original)
        if model.get("perspectives", {}).get("gui", {}).get("parent") == PREFIX + "inventory/face":
            model = model["base"]
            if "overrides" in original:
                model["overrides"] = original["overrides"]
        if key in ("best_workbench", "mech_maintenance_platform"):
            model = {"parent": PREFIX + "block/" + key}
        if key.startswith("resonance_base_") or key in ("phase_matrix_meteor", "phase_matrix_borate", "phase_matrix_rutile"):
            model = sample_top(key, model)
        elif key == "blackdog_katana" or key.startswith("katana_"):
            model["gui_light"] = "front"
            model["display"]["gui"] = blade_pose(model["elements"])
        elif (key in ANGLES or key.startswith(("froststring_bow", "hj_sat_", "lc_armor_", "lc_parts_"))
                or model.get("parent", "").startswith(PREFIX + "block/")):
            elements = geometry(model)
            if elements:
                angles = ANGLES.get(key, (28, 232, 0))
                if key in CONDUITS:
                    angles = (37, 218, 0)
                elif key.startswith("froststring_bow"):
                    angles = (0, -20, -35)
                elif key.startswith("hj_sat_"):
                    angles = (32, 25, 0)
                gui = fit(elements, angles)
                if key == "cable":
                    model["gui_light"] = "front"
                    gui["scale"][:2] = [round(gui["scale"][2] * 1.15, 4)] * 2
                if key in ("excalibur_pro", "blackdog_fire_control") or key.startswith("froststring_bow"):
                    model["gui_light"] = "front"
                    if key == "excalibur_pro":
                        gui["scale"][0] *= 1.5
                model.setdefault("display", {})["gui"] = gui
        if model != original:
            compact = key == "blackdog_katana" or key.startswith("katana_")
            data = json.dumps(model, separators=(",", ":")) if compact else json.dumps(model, indent=2)
            file.write_text(data + "\n", encoding="utf8", newline="\n")
            count += 1
    print(f"Updated {count} inventory model references/poses.")


if __name__ == "__main__":
    install()
