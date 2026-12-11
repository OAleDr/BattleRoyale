import sys, importlib
from PIL import Image
from px import Sprite
mods = sys.argv[1:]
items = []
for m in mods:
    mod = importlib.import_module(m)
    items += [v for k, v in vars(mod).items() if k.startswith('ITEMS_')][0]
cell = 280
sheet = Image.new('RGBA', (cell * len(items), 300), (34, 36, 44, 255))
for i, (iid, name, rar, fn) in enumerate(items):
    for res, scale, y in ((32, 4, 8), (64, 2, 8)):
        s = Sprite(res); fn(s); im = s.image()
        im.save(f'out/{iid}_{res}.png')
    a = Image.open(f'out/{iid}_32.png').resize((128, 128), Image.NEAREST)
    b = Image.open(f'out/{iid}_64.png').resize((128, 128), Image.NEAREST)
    sheet.alpha_composite(a, (i * cell + 8, 8)); sheet.alpha_composite(b, (i * cell + 144, 8))
    sheet.alpha_composite(Image.open(f'out/{iid}_32.png'), (i * cell + 8, 160))
    sheet.alpha_composite(Image.open(f'out/{iid}_64.png'), (i * cell + 60, 160))
sheet.save('out/sheet.png')
