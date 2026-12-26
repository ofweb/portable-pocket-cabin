"""Generate reusable hanging hardware, vanilla flower variants and double-faced wall hives."""
from pathlib import Path
import json

root = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/portable_pocket_cabin'
flowers = 'poppy dandelion cornflower oxeye_daisy blue_orchid allium azure_bluet red_tulip orange_tulip white_tulip pink_tulip lily_of_the_valley torchflower closed_eyeblossom'.split()

def save(path,data):
    (root/path).write_text(json.dumps(data,indent=2)+'\n')

def box(lo,hi,texture):
    return {'from':lo,'to':hi,'faces':{f:{'texture':'#'+texture} for f in 'up down west east north south'.split()}}

parts = [box([3,-1,3],[13,0,13],'shelf'),box([5,15,2],[11,16,14],'shelf')]
for z in [3,12]:
    parts += [box([7,0,z],[8,15,z+1],'iron'),box([6,0,z],[9,1,z+1],'brass'),box([6,14,z],[9,15,z+1],'brass')]
save('models/block/basket_hanger.json',{'textures':{'particle':'minecraft:block/spruce_planks',
     'shelf':'minecraft:block/spruce_planks','iron':'minecraft:block/iron_block','brass':'minecraft:block/gold_block'},'elements':parts})
states = [{'when':{'stage':'|'.join(str(i) for i in range(15))},'apply':{'model':'portable_pocket_cabin:block/basket_hanger'}}]
for i,name in enumerate(['flower_pot']+['potted_'+f for f in flowers]):
    states.append({'when':{'stage':str(i)},'apply':{'model':'minecraft:block/'+name}})
for i,v in enumerate(['empty','honey']):
    data = box([0,0,0],[16,16,16],'side')
    for f in ['east','west']:
        data['faces'][f]['texture']='#front'
    for f in ['up','down']:
        data['faces'][f]['texture']='#end'
    save('models/block/wall_hive_'+v+'.json',{'textures':{'particle':'minecraft:block/beehive_side','side':'minecraft:block/beehive_side',
        'end':'minecraft:block/beehive_end','front':'minecraft:block/beehive_front'+('' if i==0 else '_honey')},'elements':[data]})
    states.append({'when':{'stage':str(15+i)},'apply':{'model':'portable_pocket_cabin:block/wall_hive_'+v}})
save('blockstates/hanging_basket.json',{'multipart':states})
