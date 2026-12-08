"""The owl, Libravio's mascot and icon: its shapes, in a 512 x 512 space.

The one place it is drawn. `python scripts/build-owl.py` makes every picture of it from these shapes: the SVGs, the
Android icon layers, the Compose ImageVector, the web module and the PNG icons. Change a shape here, then build.

Shapes are plain primitives so every target can draw them: circle, ellipse, polygon (straight sides), and path (an
SVG path in absolute coordinates, for the book's curved pages). A shape with `stroke` is drawn as an outline.
"""

TEAL = '#1F5F5B'
BROWN = '#8B5A44'
BROWN_DARK = '#7A5C2E'
CREAM = '#F4E3C8'
EYE = '#FFFAF0'
INK = '#1E1B16'
GOLD = '#C99A2E'
PAPER = '#FBF7F0'
PAPER_SHADE = '#F1EBE1'
BOOK = '#2F5D50'
WHITE = '#FFFFFF'


def circle(cx, cy, r, fill=None, stroke=None, width=0):
    return {'kind': 'circle', 'cx': cx, 'cy': cy, 'r': r, 'fill': fill, 'stroke': stroke, 'width': width}


def ellipse(cx, cy, rx, ry, fill):
    return {'kind': 'ellipse', 'cx': cx, 'cy': cy, 'rx': rx, 'ry': ry, 'fill': fill}


def polygon(points, fill):
    return {'kind': 'polygon', 'points': points, 'fill': fill}


def line(x1, y1, x2, y2, stroke, width):
    return {'kind': 'polygon', 'points': [(x1, y1), (x2, y2)], 'fill': None, 'stroke': stroke, 'width': width, 'open': True}


def path(d, fill):
    return {'kind': 'path', 'd': d, 'fill': fill}


# The owl itself: ear tufts, body, face, glasses, eyes, beak. Centred near (256, 271).
FACE = [
    polygon([(150, 160), (178, 92), (214, 150)], BROWN_DARK),
    polygon([(362, 160), (334, 92), (298, 150)], BROWN_DARK),
    ellipse(256, 280, 160, 170, BROWN),
    ellipse(256, 340, 100, 100, CREAM),
    circle(196, 228, 58, fill=EYE),
    circle(316, 228, 58, fill=EYE),
    circle(196, 228, 58, stroke=INK, width=11),
    circle(316, 228, 58, stroke=INK, width=11),
    line(252, 228, 260, 228, INK, 11),
    circle(204, 237, 23, fill=INK),
    circle(324, 237, 23, fill=INK),
    circle(212, 229, 7, fill=WHITE),
    circle(332, 229, 7, fill=WHITE),
    polygon([(238, 282), (274, 282), (256, 312)], GOLD),
]

# The open book the reading owl holds, in absolute 512 coordinates (drawn after the owl, over its feet).
BOOK_PAGES = [
    path('M116 380 Q256 338 396 380 L396 444 Q256 405 116 444 Z', BOOK),
    path('M130 382 Q256 350 256 362 L256 424 Q196 404 130 432 Z', PAPER),
    path('M382 382 Q256 350 256 362 L256 424 Q316 404 382 432 Z', PAPER_SHADE),
]

# The one-colour silhouette (themed icon, notification): ears and body, with the eyes as holes and the pupils inside.
MONO_EARS = FACE[0:2]
MONO_BODY = ellipse(256, 280, 160, 170, INK)
MONO_EYE_HOLES = [circle(196, 228, 52), circle(316, 228, 52)]
MONO_PUPILS = [circle(204, 237, 23, fill=INK), circle(324, 237, 23, fill=INK)]

# Where the reading owl sits in the 512 space (scaled 0.9 and moved, as in the chosen mockup).
READING_OWL = {'scale': 0.9, 'dx': 26, 'dy': 10}


# ---------- The owl's face dressed for the time of year ----------
# Each occasion adds shapes behind the face and in front of it. Drawn on the face only (top bars, launch intro,
# the website's heading); the reading owl stays plain.

import math as _math

RED = '#C62828'
CROWN = '#E0B430'
CROWN_EDGE = '#A8801A'
PURPLE = '#7B3FB5'
PINK = '#E04A8A'
PETAL = '#F29AB8'
GREEN = '#2FA36B'
BLUE = '#2F6DB5'
SUN = '#F2B705'
SNOW = '#8FC1E3'
EGG = '#F6C4D4'
YELLOW = '#F2C230'
LEAF_ORANGE = '#E07020'
LEAF_RED = '#C0392B'
LEAF_YELLOW = '#E0A030'
VEIN = '#7A3F12'
SHINE = '#8A8A8A'


def outline(points, stroke, width, closed=True):
    return {'kind': 'polygon', 'points': points, 'fill': None, 'stroke': stroke, 'width': width, 'open': not closed}


def stroke_path(d, stroke, width):
    return {'kind': 'path', 'd': d, 'fill': None, 'stroke': stroke, 'width': width}


def _n(v):
    return f'{v:.2f}'.rstrip('0').rstrip('.')


def _turn(x, y, deg):
    a = _math.radians(deg)
    return x * _math.cos(a) - y * _math.sin(a), x * _math.sin(a) + y * _math.cos(a)


def tilted_ellipse(cx, cy, rx, ry, deg, fill):
    """An ellipse turned by deg (clockwise, as SVG's rotate), as an arc path every target draws."""
    dx, dy = _turn(rx, 0, deg)
    x1, y1, x2, y2 = cx - dx, cy - dy, cx + dx, cy + dy
    a = f'A{_n(rx)} {_n(ry)} {_n(deg)} 1 0'
    return path(f'M{_n(x1)} {_n(y1)}{a} {_n(x2)} {_n(y2)}{a} {_n(x1)} {_n(y1)}Z', fill)


def _placed(points, x, y, deg, s):
    out = []
    for px, py in points:
        tx, ty = _turn(px * s, py * s, deg)
        out.append((x + tx, y + ty))
    return out


def leaf(x, y, deg, s, fill):
    """A leaf (pointed, with its vein) centred at (x, y), turned by deg and scaled by s."""
    p = _placed([(0, -60), (34, -40), (40, 6), (0, 60), (-40, 6), (-34, -40), (0, -60)], x, y, deg, s)
    d = f'M{_n(p[0][0])} {_n(p[0][1])}C' + ' '.join(f'{_n(a)} {_n(b)}' for a, b in p[1:4]) + 'C' + \
        ' '.join(f'{_n(a)} {_n(b)}' for a, b in p[4:7]) + 'Z'
    v = _placed([(0, -50), (0, 58)], x, y, deg, s)
    return [path(d, fill), outline(v, VEIN, 5 * s, closed=False)]


def flower(x, y, s, fill):
    petals = [circle(x + 26 * s * _math.sin(_math.radians(a)), y - 26 * s * _math.cos(_math.radians(a)), 20 * s, fill=fill)
              for a in (0, 72, 144, 216, 288)]
    return petals + [circle(x, y, 15 * s, fill=YELLOW)]


def snowflake(x, y, s):
    return [outline(_placed(seg, x, y, 0, s), SNOW, 6, closed=False)
            for seg in ([(0, -20), (0, 20)], [(-17, -10), (17, 10)], [(-17, 10), (17, -10)])]


def square(x, y, size, deg, fill):
    h = size / 2
    return polygon(_placed([(-h, -h), (h, -h), (h, h), (-h, h)], x + h, y + h, deg, 1), fill)


_MASK = ('M108 228C108 166 170 156 256 194C342 156 404 166 404 228C404 290 330 302 256 262C182 302 108 290 108 228Z'
         'M154 228A42 42 0 1 0 238 228A42 42 0 1 0 154 228Z'
         'M274 228A42 42 0 1 0 358 228A42 42 0 1 0 274 228Z')

# Ids are the same in every app: the Kotlin and TypeScript names, and the website's file names, come from them.
SEASONAL = {
    'christmas': {
        'back': [],
        'front': [
            path('M124 146C150 60 260 30 352 46C400 54 424 84 430 118L404 126C396 104 380 90 360 90C380 110 390 128 392 146Z', RED),
            path('M129 126H383A21 21 0 0 1 383 168H129A21 21 0 0 1 129 126Z', EYE),
            # Borders, so the white brim and pompom show on light paper.
            stroke_path('M129 126H383A21 21 0 0 1 383 168H129A21 21 0 0 1 129 126Z', BROWN_DARK, 6),
            circle(420, 124, 26, fill=EYE),
            circle(420, 124, 26, stroke=BROWN_DARK, width=6),
        ],
    },
    'three-kings': {
        'back': [],
        'front': [
            polygon([(176, 150), (166, 66), (212, 106), (256, 46), (300, 106), (346, 66), (336, 150)], CROWN),
            outline([(176, 150), (166, 66), (212, 106), (256, 46), (300, 106), (346, 66), (336, 150)], CROWN_EDGE, 6),
            circle(166, 62, 11, fill=CROWN), circle(256, 42, 11, fill=CROWN), circle(346, 62, 11, fill=CROWN),
            circle(256, 122, 13, fill=RED), circle(210, 132, 9, fill=BLUE), circle(302, 132, 9, fill=GREEN),
        ],
    },
    'carnival': {
        'back': [tilted_ellipse(420, 130, 18, 64, 28, GREEN), tilted_ellipse(440, 170, 15, 54, 48, PINK)],
        'front': [
            dict(path(_MASK, PURPLE), evenodd=True),
            stroke_path(_MASK, CROWN, 7),
            square(60, 80, 16, 20, PINK), square(440, 320, 16, -15, YELLOW), circle(70, 380, 9, fill=BLUE),
            square(80, 440, 14, 35, GREEN),
        ],
    },
    'easter': {
        'back': [],
        'front': [
            ellipse(256, 408, 64, 78, EGG),
            outline([(196, 398), (216, 380), (236, 398), (256, 380), (276, 398), (296, 380), (316, 398)], PURPLE, 9, closed=False),
            circle(224, 438, 8, fill=GREEN), circle(256, 446, 8, fill=YELLOW), circle(288, 438, 8, fill=GREEN),
        ] + flower(80, 430, 0.8, PETAL),
    },
    'winter': {
        'back': snowflake(70, 90, 1.2) + snowflake(450, 190, 1) + snowflake(60, 300, 0.8) + snowflake(455, 410, 1.1),
        'front': [
            path('M118 368Q256 428 394 368L400 410Q256 472 112 410Z', BLUE),
            stroke_path('M160 392Q170 412 168 430M210 404Q216 424 214 444M302 404Q296 424 298 444M352 392Q342 412 344 430', EYE, 10),
            polygon([(318, 418), (362, 414), (376, 496), (332, 502)], BLUE),
            outline([(322, 452), (368, 448)], EYE, 10, closed=False),
            outline([(336, 502), (336, 511)], BLUE, 5, closed=False),
            outline([(350, 500), (350, 511)], BLUE, 5, closed=False),
            outline([(364, 498), (364, 509)], BLUE, 5, closed=False),
        ],
    },
    'spring': {
        'back': [],
        'front': [
            stroke_path('M150 150Q130 110 120 96', GREEN, 7),
            tilted_ellipse(118, 140, 12, 24, -50, GREEN),
        ] + flower(152, 110, 1, PETAL) + flower(352, 120, 0.7, EYE) + [
            tilted_ellipse(440 + _turn(-14, 0, -20)[0], 300 + _turn(-14, 0, -20)[1], 16, 24, -20, YELLOW),
            tilted_ellipse(440 + _turn(14, 0, 20)[0], 300 + _turn(14, 0, 20)[1], 16, 24, 20, YELLOW),
            polygon([(437, 282), (443, 282), (443, 318), (437, 318)], INK),
        ],
    },
    'summer': {
        'back': [outline(_placed([(0, -44), (0, -58)], 446, 70, a, 1), SUN, 8, closed=False) for a in range(0, 360, 45)]
                + [circle(446, 70, 32, fill=SUN)],
        'front': [
            circle(196, 228, 62, fill=INK), circle(316, 228, 62, fill=INK),
            circle(196, 228, 62, stroke=RED, width=8), circle(316, 228, 62, stroke=RED, width=8),
            stroke_path('M250 220Q256 206 262 220', RED, 10),
            outline([(160, 210), (190, 180)], SHINE, 10, closed=False),
            outline([(280, 210), (310, 180)], SHINE, 10, closed=False),
        ],
    },
    'autumn': {
        'back': leaf(440, 300, 40, 0.6, LEAF_RED) + leaf(70, 400, -30, 0.5, LEAF_YELLOW),
        'front': leaf(256, 96, -35, 0.9, LEAF_ORANGE),
    },
}

# The reading owl's own extras where the face's would cover its book (in its 512 space, after its move): the scarf
# sits higher, on its chest, its end falling over the book; the egg stands beside the book.
SEASONAL_READING = {
    'winter': {
        'front': [
            path('M126 304Q256 346 386 304L390 334Q256 378 122 334Z', BLUE),
            stroke_path('M164 322Q172 338 170 352M212 332Q217 348 215 362M300 332Q295 348 297 362M348 322Q340 338 342 352', EYE, 9),
            polygon([(300, 338), (338, 334), (348, 404), (310, 410)], BLUE),
            outline([(304, 368), (344, 364)], EYE, 9, closed=False),
            outline([(314, 410), (314, 419)], BLUE, 5, closed=False),
            outline([(327, 408), (327, 417)], BLUE, 5, closed=False),
            outline([(340, 406), (340, 415)], BLUE, 5, closed=False),
        ],
    },
    'easter': {
        'front': [
            ellipse(440, 400, 34, 44, EGG),
            outline([(410, 392), (420, 382), (430, 392), (440, 382), (450, 392), (460, 382), (470, 392)], PURPLE, 7, closed=False),
            circle(426, 418, 5, fill=GREEN), circle(440, 424, 5, fill=YELLOW), circle(454, 418, 5, fill=GREEN),
        ] + flower(78, 410, 0.7, PETAL),
    },
}
