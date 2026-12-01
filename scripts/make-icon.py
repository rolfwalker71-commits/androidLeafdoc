#!/usr/bin/env python3
"""Renders the Leafdoc icon from the iOS Icon Composer layers (iospaperless/AppIcon.icon) with Pillow.
Outputs: icon.png (1024 px, full-bleed, for the GitHub release / repohub) and the adaptive launcher foreground.
Usage: python3 scripts/make-icon.py"""
import math, os
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.join(os.path.dirname(__file__), '..')
SS = 4  # supersampling


def arc(cx, cy, r, a0, a1, n=12):
    return [(cx + r * math.cos(math.radians(a0 + (a1 - a0) * i / n)), cy + r * math.sin(math.radians(a0 + (a1 - a0) * i / n))) for i in range(n + 1)]


def sheet():
    p = [(312, 176), (590, 176), (752, 338), (752, 808)]
    p += arc(712, 808, 40, 0, 90)          # bottom right
    p += [(312, 848)]
    p += arc(312, 808, 40, 90, 180)        # bottom left
    p += [(272, 216)]
    p += arc(312, 216, 40, 180, 270)       # top left
    return p


def fold():
    return [(590, 176), (590, 298)] + arc(630, 298, 40, 180, 90) + [(752, 338)]


def cubic(p0, p1, p2, p3, n=40):
    out = []
    for i in range(n + 1):
        t = i / n
        a = (1 - t) ** 3; b = 3 * (1 - t) ** 2 * t; c = 3 * (1 - t) * t * t; d = t ** 3
        out.append((a * p0[0] + b * p1[0] + c * p2[0] + d * p3[0], a * p0[1] + b * p1[1] + c * p2[1] + d * p3[1]))
    return out


def quad(p0, p1, p2, n=30):
    return [((1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * p1[0] + t * t * p2[0], (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * p1[1] + t * t * p2[1]) for t in (i / n for i in range(n + 1))]


def leaf():
    return cubic((388, 712), (372, 528), (478, 404), (662, 368)) + cubic((662, 368), (688, 552), (618, 694), (388, 712))


def transform(pts, fn):
    return [fn(x, y) for x, y in pts]


def back_tf(x, y):
    x, y = x + 34, y - 6
    a = math.radians(10)
    dx, dy = x - 512, y - 512
    return 512 + dx * math.cos(a) - dy * math.sin(a), 512 + dx * math.sin(a) + dy * math.cos(a)


def poly_line(d, pts, color, width):
    d.line(pts, fill=color, width=width, joint='curve')
    r = width / 2
    for x, y in (pts[0], pts[-1]):
        d.ellipse((x - r, y - r, x + r, y + r), fill=color)


def layer(draw_fn, size, scale, offset, shadow=0.0):
    """Draws one layer onto a transparent canvas; optional soft neutral shadow below it."""
    img = Image.new('RGBA', (size * SS, size * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    f = lambda pts: [((x * scale + offset) * SS, (y * scale + offset) * SS) for x, y in pts]
    draw_fn(d, f, scale * SS)
    if shadow > 0:
        alpha = img.split()[3].filter(ImageFilter.GaussianBlur(14 * scale * SS))
        sh = Image.new('RGBA', img.size, (0, 0, 0, 0))
        sh.putalpha(alpha.point(lambda v: int(v * shadow)))
        sh = sh.transform(sh.size, Image.AFFINE, (1, 0, 0, 0, 1, -10 * scale * SS))
        base = Image.new('RGBA', img.size, (0, 0, 0, 0))
        base.alpha_composite(sh)
        base.alpha_composite(img)
        img = base
    return img.resize((size, size), Image.LANCZOS)


def draw_back(d, f, s):
    d.polygon(f(transform(sheet(), back_tf)), fill='#DDEEE3')


def draw_sheet(d, f, s):
    d.polygon(f(sheet()), fill='#FFFFFF')
    d.polygon(f(fold()), fill='#CFE6D6')
    x, y = f([(344, 248)])[0]; x2, y2 = f([(558, 276)])[0]
    d.rounded_rectangle((x, y, x2, y2), radius=14 * s, fill='#1E8E4E')
    x, y = f([(344, 300)])[0]; x2, y2 = f([(494, 322)])[0]
    d.rounded_rectangle((x, y, x2, y2), radius=11 * s, fill='#BFD8C6')


def draw_leaf(d, f, s):
    d.polygon(f(leaf()), fill='#17803F')
    poly_line(d, f(quad((412, 686), (510, 556), (632, 408))), '#FFFFFF', int(14 * s))
    poly_line(d, f([(388, 712), (366, 736)]), '#17803F', int(20 * s))


def artwork(size, scale, offset):
    img = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    img.alpha_composite(layer(draw_back, size, scale, offset, 0.25))
    img.alpha_composite(layer(draw_sheet, size, scale, offset, 0.5))
    img.alpha_composite(layer(draw_leaf, size, scale, offset, 0.25))
    return img


def gradient(size):
    top, bottom = (77, 185, 115), (20, 98, 50)
    g = Image.new('RGBA', (1, size))
    for y in range(size):
        t = y / (size - 1)
        g.putpixel((0, y), tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(3)) + (255,))
    return g.resize((size, size))


# icon.png: full-bleed square like the iOS asset (iOS and repohub round the corners themselves)
icon = gradient(1024)
icon.alpha_composite(artwork(1024, 1.0, 0))
icon.convert('RGB').save(os.path.join(ROOT, 'icon.png'))

# Adaptive icon foreground: 108 dp canvas, artwork inside the 66 dp safe zone (432 px at xxxhdpi)
fg = artwork(432, 432 / 1024 * 0.80, 432 * 0.10)
fg.save(os.path.join(ROOT, 'app/src/main/res/drawable-nodpi/ic_launcher_fg.png'))
print('icon.png and ic_launcher_fg.png written')
