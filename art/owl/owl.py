"""The flat owl: its shapes, in a 512 x 512 space.

The apps show the 3D owl (art/owl/3d), modelled on this one. This drawing is still the browser tab's icon, Android's
one-colour and notification icons, and the store banner's owl: `python scripts/build-owl.py` makes them from these
shapes. Change a shape here, then build.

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
