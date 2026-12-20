"""Builds design/status-preview.png: the Status picture in each state on light and dark cards."""
import os, re, math
from PIL import Image, ImageDraw
HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'android-app', 'app', 'src', 'main', 'res')
def png(n): return Image.open(os.path.join(RES, 'drawable-nodpi', n + '.png')).convert('RGBA')
def waves(n, colour):
    S = 3; im = Image.new('RGBA', (680 * S, 600 * S), (0, 0, 0, 0))
    xml = open(os.path.join(RES, 'drawable', n + '.xml'), encoding='utf-8').read()
    for p in re.findall(r'<path(.*?)/>', xml, re.S):
        x0, y0, rad, x1, y1 = map(float, re.search(r'M([\d.]+),([\d.]+)A([\d.]+),[\d.]+ 0 0 1 ([\d.]+),([\d.]+)', p).groups())
        al = re.search(r'strokeAlpha="([^"]+)"', p); al = float(al.group(1)) if al else 1
        # centre of the circle through both points (sweep = clockwise on screen)
        mx, my, dx, dy = (x0 + x1) / 2, (y0 + y1) / 2, x1 - x0, y1 - y0
        h = math.sqrt(max(rad * rad - (dx * dx + dy * dy) / 4, 0)); L = math.hypot(dx, dy)
        cx, cy = mx - h * dy / L, my + h * dx / L
        a0, a1 = math.degrees(math.atan2(y0 - cy, x0 - cx)), math.degrees(math.atan2(y1 - cy, x1 - cx))
        layer = Image.new('RGBA', im.size, (0, 0, 0, 0)); d = ImageDraw.Draw(layer)
        d.arc([(cx - rad) * S, (cy - rad) * S, (cx + rad) * S, (cy + rad) * S], a0, a1, fill=colour + (int(255 * al),), width=9 * S)
        im = Image.alpha_composite(im, layer)
    return im.resize((680, 600), Image.LANCZOS)
BLUE, GREEN = (0x1E, 0x6F, 0xD9), (0x1E, 0x9E, 0x5A)
sheet = Image.new('RGB', (3 * 720, 2 * 640), (233, 237, 243))
for row, bg in enumerate([(243, 244, 250), (31, 33, 38)]):
    for col, state in enumerate(['headset', 'phone', 'none']):
        card = Image.new('RGBA', (680, 600), bg + (255,))
        card = Image.alpha_composite(card, png('il_person'))
        if state == 'headset':
            card = Image.alpha_composite(Image.alpha_composite(card, png('il_headset_on')), waves('il_headset_waves', BLUE))
        if state == 'phone':
            card = Image.alpha_composite(Image.alpha_composite(card, png('il_phone_on')), waves('il_phone_waves', GREEN))
        sheet.paste(card.convert('RGB'), (20 + col * 720, 20 + row * 640))
sheet.save(os.path.join(HERE, 'status-preview.png'))
