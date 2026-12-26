"""Generate the greenhouse wall niches. Each growth stage shares the same frame."""
import json
from pathlib import Path

assets = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/portable_pocket_cabin'
parts = []
elements = []
textures = {}

def box(x, y, z, width, height, depth, texture):
    textures[texture] = 'minecraft:block/' + texture
    elements.append(dict(
        **{'from': [x,y,z]}, to=[x+width,y+height,z+depth],
        faces={side: {'texture': '#'+texture} for side in 'north south west east up down'.split()}))

def save(name):
    model = 'culture_' + name
    data = dict(textures=dict(textures, particle='minecraft:block/polished_blackstone'), elements=elements)
    (assets / 'models/block' / (model+'.json')).write_text(json.dumps(data)+'\n')
    part = {'apply': {'model': 'portable_pocket_cabin:block/'+model}}
    if parts:
        part['when'] = {'stage': str(len(parts))}
    parts.append(part)
    textures.clear()
    elements.clear()

box(7,2,.25,2,12,15.5,'obsidian')
for y in (0,14):
    box(.125,y,0,15.75,2,16,'polished_blackstone_bricks')
    for x in (0,15):
        box(x,y+.25,6,1,1.5,4,'gold_block')
for z in (0,14):
    box(1,2,z+.125,14,12,1.75,'polished_blackstone')
    for y in (3,12):
        box(.5,y,z,15,1,2,'gold_block')
save('frame')

for kind in ['luminous','blaze','magma','quartz']:
    for age in range(4):
        for x in [4,12]:
            if kind == 'magma':
                box(x-3,2,3,6,3,10,'deepslate_tiles')
                box(x-2,5,4,4,1+age,8,'magma')
                for i in range(age):
                    box(x-1,8+i,4+i*3,2,2,2,'orange_concrete' if i<2 else 'shroomlight')
            elif kind == 'luminous':
                for i,z in enumerate([8,4,12][:age+1]):
                    h = 2+age*2-i*2
                    box(x-1,14-h,z-1,2,h,2,'warped_stem')
                    r = 2 if age else 1
                    box(x-r,13-h,z-r,r*2,r+1,r*2,'glowstone' if age==3 else 'shroomlight')
            else:
                hot = kind == 'blaze'
                box(x-3,2,3,6,1,10,'magma' if hot else 'amethyst_block')
                for i,z in enumerate([8,5,11][:age+1]):
                    h = 1+age*3-i*2
                    if hot:
                        z = [8,4,12][i]
                        # Suspended golden rods surround a floating ember.
                        y = 3+age if i == 0 else 3+i
                        if i==0:
                            r = 1+age*.5
                            box(x-r,y,8-r,r*2,r*2,r*2,'shroomlight')
                            box(x-1,y+r*2,7,2,max(1,age),2,'gold_block')
                        else:
                            box(x-1,y,z-1,2,h-1,2,'gold_block')
                            box(x-1,y+h-1,z-1,2,1,2,'orange_concrete')
                    else:
                        box(x-1.5,3,z-1.5,3,h,3,'quartz_block_side')
                        box(x-1,3+h,z-1,2,1,2,'snow')
                        if i:
                            for element in elements[-2:]:
                                element['rotation']=dict(origin=[x,3,z],axis='x',angle=-22.5 if i==1 else 22.5)
                if age==3:
                    for z in [3,12]:
                        box(x-.5,11,z,1,1,1,'glowstone' if hot else 'sea_lantern')
        save(kind+'_'+str(age))
(assets/'blockstates/culture_pedestal.json').write_text(json.dumps(dict(multipart=parts),indent=2)+'\n')
