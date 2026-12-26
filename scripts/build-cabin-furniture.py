"""Generate the cabin furniture's block models, rotations and item references."""
import json
from pathlib import Path

assets = Path(__file__).resolve().parents[1] / "src/main/resources/assets/portable_pocket_cabin"
materials = dict(timber="dark_oak_planks", wood="spruce_planks", detail="stripped_spruce_log",
                 gold="gold_block", fabric="cyan_wool", cream="white_wool",
                 red="red_wool", dark="red_terracotta", ochre="yellow_wool",
                 leather="brown_wool", book="bookshelf", latch="polished_blackstone")


def box(material, x, y, z, end_x, end_y, end_z, tilt=None):
    piece = {"from": [x, y, z], "to": [end_x, end_y, end_z],
             "faces": {side: {"texture": "#" + material} for side in "north south west east up down".split()}}
    if tilt:
        piece["rotation"] = dict(axis="x", angle=tilt[1], origin=[8, y+1, tilt[0]])
    return piece


def write(path, data):
    (assets / path).write_text(json.dumps(data, indent=2) + "\n")


def model(name, parts, particle="wood"):
    used = {face["texture"][1:] for part in parts for face in part["faces"].values()}
    textures = {k: "minecraft:block/" + v for k, v in materials.items() if k in used}
    textures["particle"] = "minecraft:block/" + materials[particle]
    output = {"parent": "minecraft:block/block", "textures": textures}
    header = json.dumps(output, indent=2)[:-2]
    lines = ",\n    ".join(json.dumps(piece) for piece in parts)
    (assets / f"models/block/{name}.json").write_text(header + ',\n  "elements": [\n    ' + lines + '\n  ]\n}\n')


def states(name, options=None):
    variants = {}
    for facing, yaw in zip(["north", "east", "south", "west"], range(0, 360, 90)):
        for suffix, block in (options or {"": name}).items():
            if name == "woven_rug" and yaw:
                break
            key = "" if name == "woven_rug" else "facing=" + facing + suffix
            variants[key] = {"model": "portable_pocket_cabin:block/" + block, "y": yaw}
    write(f"blockstates/{name}.json", {"variants": variants})
    write(f"items/{name}.json", {"model": {"type": "minecraft:model",
                                         "model": "portable_pocket_cabin:block/" + name}})


def feet(xs, zs, height, size=2):
    return [box("timber", x, 0, z, x+size, height, z+size) for x in xs for z in zs]


def upholstery(left, right, color):
    # Arms disappear only at matching joins. Keep a cushion seam between modules.
    pieces = feet([1, 13], [1, 13], 3)
    pieces += [box("timber", 0, 3, 0, 16, 5, 16), box("wood", 0, 5, 0, 16, 6, 16),
               box(color, 0, 6, 13, 16, 16, 16),
               box(color, 3 if left else .1, 6, .35, 13 if right else 15.9, 10, 13),
               box(color, 2 if left else .25, 10, 11, 14 if right else 15.75, 15.75, 13)]
    for x in [5, 11]:
        pieces.append(box("gold", x-.4, 12.5, 10.9, x+.4, 13.3, 11))
    for x, arm in [(0, left), (13, right)]:
        if arm:
            pieces.extend([box("wood", x, 6, .5, x+3, 11, 13),
                           box(color, x, 11, 0, x+3, 13, 13),
                           box("gold", x+1, 8, .25, x+2, 9, .5)])
    return pieces


model("armchair", upholstery(True, True, "red"))
states("armchair")
sofa = {}
for west, east, name in [(True, True, "sofa"), (False, True, "sofa_right"),
                         (True, False, "sofa_left"), (False, False, "sofa_middle")]:
    model(name, upholstery(west, east, "fabric"))
    sofa[f",left={str(not west).lower()},right={str(not east).lower()}"] = name
states("sofa", sofa)

for rocker in [True, False]:
    frame = [box("wood", 2, 7, 2, 14, 9, 14), box("leather" if rocker else "fabric", 2, 9, 2, 14, 10, 12),
             box("wood", 2, 14, 12, 14, 16, 14), box("timber", 5, 10, 12.5, 6, 14, 13.5),
             box("timber", 10, 10, 12.5, 11, 14, 13.5), box("gold", 7, 14.5, 11.9, 9, 15.5, 12)]
    for x in [2, 12]:
        frame += [box("timber", x, 2 if rocker else 0, 3, x+2, 7, 5),
                  box("timber", x, 2 if rocker else 0, 12, x+2, 14, 14)]
        if rocker:
            frame += [box("wood", x, 0, 3, x+2, 2, 13),
                      box("wood", x, 0, 0, x+2, 2, 3, (3, 22.5)),
                      box("wood", x, 0, 13, x+2, 2, 16, (13, -22.5)),
                      box("detail", x, 10, 3, x+2, 12, 5), box("timber", x-.5, 12, 2, x+2.5, 13, 12)]
    title = "rocking_chair" if rocker else "dining_chair"
    model(title, frame)
    states(title)

model("bench", [box("wood", 0, 8, 2, 16, 10, 14), box("timber", 1, 3, 7, 15, 5, 9)] +
      [box("detail", x, 0, 3, x+2, 8, 13) for x in [2, 12]])
states("bench")

model("dining_table", feet([1, 13], [1, 13], 11) +
      [box("timber", 1, 11, 1, 15, 13, 15), box("wood", 0, 13, .25, 16, 15, 15.75), box("wood", 0, 15, 0, 16, 16, 16),
       box("detail", 0, 14, 0, 16, 15, .25), box("detail", 0, 14, 15.75, 16, 15, 16)])
states("dining_table")

model("bedside_table", feet([1, 13], [1, 13], 3) +
      [box("timber", 1, 3, 1.5, 15, 14, 15), box("wood", 0, 14, 0, 16, 16, 16)] +
      [part for y in (3.5, 9) for part in
       (box("wood", 1.5, y, 1, 14.5, y+4.5, 1.5),
        box("latch", 6, y+1, .75, 10, y+3, 1), box("gold", 7, y+1.5, .15, 9, y+2.5, .75))])
states("bedside_table")

model("cabin_bookshelf", [
    box("book", 1, 0, 1.5, 15, 16, 15), box("timber", 0, 0, 0, 16, 1, 16),
    box("wood", 0, 15, 0, 16, 16, 16), box("timber", 1, 7.5, 1, 15, 8.5, 16),
    box("wood", 0, 1, .5, 1, 15, 16), box("wood", 15, 1, .5, 16, 15, 16),
    box("timber", 1, 1, 15, 15, 7.5, 16), box("timber", 1, 8.5, 15, 15, 15, 16)])
states("cabin_bookshelf")

model("wall_shelf", [box("wood", 0, 13, 3, 16, 16, 16)] +
      [part for x in [2, 12] for part in
       (box("timber", x, 6, 13, x+2, 13, 16), box("timber", x, 11, 6, x+2, 13, 13),
        box("gold", x+.5, 7, 12.9, x+1.5, 8, 13), box("detail", x, 9, 10, x+2, 11, 13))])
states("wall_shelf")

# A tiled, symmetrical woven motif. The inlays sit just above the wool backing.
rug = [box("dark", 0, 0, 0, 16, .9, 16), box("red", 1, .9, 1, 15, .95, 15)]
for i in [1, 14]:
    rug.extend([box("ochre", 1, .95, i, 15, 1, i+1), box("ochre", i, .95, 2, i+1, 1, 14)])
for n in range(5):
    for y in [3+n, 12-n]:
        rug.append(box("cream" if n < 2 else "ochre", 7-n, .95, y, 9+n, 1, y+1))
for n in range(3):
    for y in [5+n, 10-n]:
        rug.append(box("dark", 7-n, 1, y, 9+n, 1.05, y+1))
rug.append(box("cream", 7, 1.05, 7, 9, 1.1, 9))
model("woven_rug", rug, "red")
states("woven_rug")
