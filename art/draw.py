"""Makes every picture of the project from icon.svg.

    pip install cairosvg pillow
    python3 art/draw.py path/to/Poppins-Bold.ttf

The app icon becomes Android vector drawables. The TV banner and the Kodi icon stay PNG, which is what those launchers expect.
"""
import io, os, re, sys
import cairosvg
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '../app/src/main/res/')
SVG = open(os.path.join(HERE, 'icon.svg'), encoding='utf-8').read()
SKY = '  <rect width="512" height="512" fill="url(#sky)"/>\n'
CLEAR = SVG.replace(SKY, '')
HEAD = '<?xml version="1.0" encoding="utf-8"?>\n<!-- Made by art/draw.py from art/icon.svg -->\n'


def attributes(tag):
    return dict(re.findall(r'([\w-]+)="([^"]*)"', tag))


def gradient(name, box):
    """An SVG gradient, whose ends are parts of a box, as an Android one."""
    top, stops = re.search(r'<linearGradient id="%s"([^>]*)>(.*?)</linearGradient>' % name, SVG, re.S).groups()
    a = {k: float(v) for k, v in attributes(top).items()}
    x, y, w, h = box
    out = '            <aapt:attr name="android:fillColor">\n                <gradient android:type="linear" android:startX="%.1f" android:startY="%.1f" android:endX="%.1f" android:endY="%.1f">\n' % (
        x + a['x1'] * w, y + a['y1'] * h, x + a['x2'] * w, y + a['y2'] * h)
    for s in re.findall(r'<stop[^>]*>', stops):
        s = attributes(s)
        out += '                    <item android:offset="%s" android:color="%s" />\n' % (s['offset'], s['stop-color'])
    return out + '                </gradient>\n            </aapt:attr>\n'


def circle(a):
    x, y, r = float(a['cx']), float(a['cy']), float(a['r'])
    return 'M%g %gA%g %g 0 1 1 %g %gA%g %g 0 1 1 %g %gZ' % (x - r, y, r, r, x + r, y, r, r, x - r, y)


def vector(size, scale, sky=False, plain=False):
    """scale: how much of the picture the drawing fills. plain: one colour, for themed icons."""
    move = 256 * (1 - scale)
    out = HEAD + '<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt" android:width="%ddp" android:height="%ddp" android:viewportWidth="512" android:viewportHeight="512">\n' % (size, size)
    if sky:
        out += '    <group>\n        <path android:pathData="M96 0H416A96 96 0 0 1 512 96V416A96 96 0 0 1 416 512H96A96 96 0 0 1 0 416V96A96 96 0 0 1 96 0Z">\n' + gradient('sky', (0, 0, 512, 512)) + '        </path>\n    </group>\n'
    out += '    <group android:scaleX="%.4f" android:scaleY="%.4f" android:translateX="%.2f" android:translateY="%.2f">\n' % (scale, scale, move, move)
    for tag in re.findall(r'<(?:circle|path)[^>]*>', CLEAR):
        a = attributes(tag)
        data = a.get('d') or circle(a)
        if a['fill'] == 'none':
            out += '        <path android:pathData="%s" android:strokeColor="%s" android:strokeWidth="%s" />\n' % (data, '#ffffff' if plain else a['stroke'], a['stroke-width'])
        elif a['fill'].startswith('url') and not plain:
            out += '        <path android:pathData="%s">\n' % data + gradient('moon', (92, 92.7, 321.4, 327.3)) + '        </path>\n'
        else:
            out += '        <path android:pathData="%s" android:fillColor="%s" />\n' % (data, '#ffffff' if plain else a['fill'])
    return out + '    </group>\n</vector>\n'


def write(path, text):
    os.makedirs(os.path.dirname(RES + path), exist_ok=True)
    open(RES + path, 'w', encoding='utf-8', newline='\n').write(text)


def draw(svg, size):
    return Image.open(io.BytesIO(cairosvg.svg2png(bytestring=svg.encode(), output_width=size, output_height=size))).convert('RGBA')


write('drawable/icon_front.xml', vector(108, 0.8))
write('drawable/icon_plain.xml', vector(108, 0.8, plain=True))
write('mipmap-anydpi/icon.xml', vector(48, 1.15, sky=True))
write('mipmap-anydpi-v26/icon.xml', HEAD + '''<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/icon_back" />
    <foreground android:drawable="@drawable/icon_front" />
    <monochrome android:drawable="@drawable/icon_plain" />
</adaptive-icon>
''')

sky = draw(re.sub(r'(?s)  <circle cx="256" cy="256".*(?=</svg>)', '', SVG), 640).resize((640, 360))
sky.alpha_composite(draw(CLEAR, 300), (4, 30))
ImageDraw.Draw(sky).text((284, 176), 'Moondisc', font=ImageFont.truetype(sys.argv[1], 66), fill='#f4f6ff', anchor='lm')
sky.convert('RGB').save(RES + 'drawable-xhdpi/banner.png')
draw(SVG, 512).convert('RGB').save(os.path.join(HERE, '../kodi/context.moondisc/resources/icon.png'))
