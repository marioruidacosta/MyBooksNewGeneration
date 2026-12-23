"""Makes every picture of the owl from art/owl/owl.py.

    python scripts/build-owl.py            writes the files (and the PNGs, through headless Edge)
    python scripts/build-owl.py --check    checks the owl fits the icon safe zones and the written files are current,
                                           and the 3D owl's pictures too (scripts/draw-owl.py)

Writes: the master SVGs (art/owl/), the Android icon layers and notification icon, the Compose ImageVectors
(OwlArt.kt), the web module (web/src/brand/owl.ts), the web and store PNG icons, and the favicons.
"""
import base64
import importlib.util
import json
import math
import os
import subprocess
import sys
import tempfile
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
spec = importlib.util.spec_from_file_location('owl', os.path.join(ROOT, 'art', 'owl', 'owl.py'))
owl = importlib.util.module_from_spec(spec)
spec.loader.exec_module(owl)
sys.path.insert(0, os.path.join(ROOT, 'art', 'owl'))
import pictures  # noqa: E402

# The owl's own centre in the 512 space: where it is scaled around.
CX, CY = 256, 271
# Android's adaptive icon: a 108 dp canvas whose centre 66 dp circle is never cut by any mask.
ADAPTIVE, SAFE_RADIUS = 108, 33
# A maskable web icon: the centre 80% circle is safe.
MASKABLE_RADIUS = 0.4 * 512


def moved_path(d, s, dx, dy):
    """An absolute SVG path (M L H V C Q A Z) scaled by s and moved by (dx, dy)."""
    import re
    out = []
    for cmd, args in re.findall(r'([MLHVCQAZ])([^MLHVCQAZ]*)', d):
        v = [float(x) for x in re.findall(r'-?\d+(?:\.\d+)?', args)]
        if cmd in 'MLCQ':
            v = [x * s + (dx if i % 2 == 0 else dy) for i, x in enumerate(v)]
        elif cmd == 'H':
            v = [x * s + dx for x in v]
        elif cmd == 'V':
            v = [x * s + dy for x in v]
        elif cmd == 'A':
            w = []
            for i in range(0, len(v), 7):
                rx, ry, rot, large, sweep, x, y = v[i:i + 7]
                w += [rx * s, ry * s, rot, large, sweep, x * s + dx, y * s + dy]
            v = w
        out.append(cmd + ' '.join(n(x) for x in v))
    return ''.join(out)


def moved(shape, s, dx, dy):
    """[shape] scaled by s and moved by (dx, dy)."""
    t = dict(shape)
    k = shape['kind']
    if k == 'path':
        t['d'] = moved_path(shape['d'], s, dx, dy)
    elif k == 'circle':
        t.update(cx=shape['cx'] * s + dx, cy=shape['cy'] * s + dy, r=shape['r'] * s)
    elif k == 'ellipse':
        t.update(cx=shape['cx'] * s + dx, cy=shape['cy'] * s + dy, rx=shape['rx'] * s, ry=shape['ry'] * s)
    elif k == 'polygon':
        t['points'] = [(x * s + dx, y * s + dy) for x, y in shape['points']]
    if shape.get('width'):
        t['width'] = shape['width'] * s
    return t


def around(shapes, s, cx, cy):
    """Scaled by s around the owl's centre, which lands on (cx, cy)."""
    return [moved(sh, s, cx - CX * s, cy - CY * s) for sh in shapes]


def n(v):
    return f'{v:.2f}'.rstrip('0').rstrip('.')


def d_of(shape):
    """The shape as an SVG path (absolute coordinates): what every target can draw."""
    k = shape['kind']
    if k == 'circle':
        cx, cy, r = shape['cx'], shape['cy'], shape['r']
        return f'M{n(cx - r)} {n(cy)}A{n(r)} {n(r)} 0 1 0 {n(cx + r)} {n(cy)}A{n(r)} {n(r)} 0 1 0 {n(cx - r)} {n(cy)}Z'
    if k == 'ellipse':
        cx, cy, rx, ry = shape['cx'], shape['cy'], shape['rx'], shape['ry']
        return f'M{n(cx - rx)} {n(cy)}A{n(rx)} {n(ry)} 0 1 0 {n(cx + rx)} {n(cy)}A{n(rx)} {n(ry)} 0 1 0 {n(cx - rx)} {n(cy)}Z'
    if k == 'polygon':
        pts = shape['points']
        body = 'M' + 'L'.join(f'{n(x)} {n(y)}' for x, y in pts)
        return body if shape.get('open') else body + 'Z'
    return shape['d']


def extent(shape):
    """Points on the shape's outer edge (with half its outline), to check it fits a circle."""
    half = (shape.get('width') or 0) / 2
    k = shape['kind']
    if k == 'circle':
        return [(shape['cx'] + (shape['r'] + half) * math.cos(a), shape['cy'] + (shape['r'] + half) * math.sin(a))
                for a in (i * math.pi / 32 for i in range(64))]
    if k == 'ellipse':
        return [(shape['cx'] + shape['rx'] * math.cos(a), shape['cy'] + shape['ry'] * math.sin(a))
                for a in (i * math.pi / 32 for i in range(64))]
    if k == 'polygon':
        return [(x + dx * half, y + dy * half) for x, y in shape['points'] for dx in (-1, 0, 1) for dy in (-1, 0, 1)]
    return []


def radius(shapes, cx, cy):
    return max(math.hypot(x - cx, y - cy) for sh in shapes for x, y in extent(sh))


# How big the owl may be so its farthest point stays inside [limit] around the centre.
FACE_REACH = radius(owl.FACE, CX, CY)
ADAPTIVE_SCALE = (SAFE_RADIUS - 1) / FACE_REACH
MASKABLE_SCALE = (MASKABLE_RADIUS - 6) / FACE_REACH


def colour(c):
    return c.lower()


# ---------- SVG ----------

def svg_shape(sh):
    d = d_of(sh)
    if sh.get('stroke'):
        return f'<path d="{d}" fill="none" stroke="{colour(sh["stroke"])}" stroke-width="{n(sh["width"])}" stroke-linecap="round"/>'
    rule = ' fill-rule="evenodd"' if sh.get('evenodd') else ''
    return f'<path d="{d}" fill="{colour(sh["fill"])}"{rule}/>'


def svg(shapes, size=512, background=None, rounded=0):
    bg = f'<rect width="{size}" height="{size}" rx="{rounded}" fill="{colour(background)}"/>' if background else ''
    body = ''.join(svg_shape(sh) for sh in shapes)
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {size} {size}" width="{size}" height="{size}">{bg}{body}</svg>\n'


def reading_shapes():
    r = owl.READING_OWL
    return [moved(sh, r['scale'], r['dx'], r['dy']) for sh in owl.FACE] + owl.BOOK_PAGES


def mono_svg(shapes_ears, body, holes, pupils, size=512):
    hole_d = ''.join(d_of(h) for h in holes)
    ears = ''.join(f'<path d="{d_of(e)}" fill="#1e1b16"/>' for e in shapes_ears)
    pup = ''.join(f'<path d="{d_of(p)}" fill="#1e1b16"/>' for p in pupils)
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {size} {size}" width="{size}" height="{size}">{ears}'
            f'<path d="{d_of(body)}{hole_d}" fill="#1e1b16" fill-rule="evenodd"/>{pup}</svg>\n')


# ---------- Android ----------

GENERATED_XML = '<!-- Generated by scripts/build-owl.py from art/owl/owl.py: change the owl there and build. -->\n'


def vector(paths, size, dp):
    head = (f'<?xml version="1.0" encoding="utf-8"?>\n{GENERATED_XML}'
            f'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            f'    android:width="{dp}dp"\n    android:height="{dp}dp"\n'
            f'    android:viewportWidth="{size}"\n    android:viewportHeight="{size}">\n')
    return head + ''.join(paths) + '</vector>\n'


def vpath(sh):
    d = d_of(sh)
    if sh.get('stroke'):
        return (f'    <path\n        android:pathData="{d}"\n        android:strokeColor="{sh["stroke"]}"\n'
                f'        android:strokeWidth="{n(sh["width"])}"\n        android:strokeLineCap="round" />\n')
    return f'    <path\n        android:pathData="{d}"\n        android:fillColor="{sh["fill"]}" />\n'


def mono_vector(s, centre, size, dp, colour_hex):
    ears = around(owl.MONO_EARS, s, centre, centre)
    body = around([owl.MONO_BODY], s, centre, centre)[0]
    holes = around(owl.MONO_EYE_HOLES, s, centre, centre)
    pupils = around(owl.MONO_PUPILS, s, centre, centre)
    paths = [f'    <path\n        android:pathData="{d_of(e)}"\n        android:fillColor="{colour_hex}" />\n' for e in ears]
    paths.append(f'    <path\n        android:fillType="evenOdd"\n        android:pathData="{d_of(body)}{"".join(d_of(h) for h in holes)}"\n'
                 f'        android:fillColor="{colour_hex}" />\n')
    paths += [f'    <path\n        android:pathData="{d_of(p)}"\n        android:fillColor="{colour_hex}" />\n' for p in pupils]
    return vector(paths, size, dp)


# ---------- Compose ----------

def seasonal_shapes(occasion):
    """The face dressed for [occasion]: its extras behind the face, the face, its extras in front."""
    dress = owl.SEASONAL[occasion]
    return dress['back'] + owl.FACE + dress['front']


def reading_seasonal_shapes(occasion):
    """The reading owl dressed for [occasion]: the face's extras moved with it, the book, then any extras of its own."""
    r = owl.READING_OWL
    dress = owl.SEASONAL[occasion]
    own = owl.SEASONAL_READING.get(occasion, {})
    at = lambda shapes: [moved(sh, r['scale'], r['dx'], r['dy']) for sh in shapes]
    back = own.get('back', at(dress['back']))
    front = own.get('front', at(dress['front']))
    return back + reading_shapes() + front


def camel(occasion):
    return ''.join(w.capitalize() for w in occasion.split('-'))


def kotlin(face, reading):
    def parts(shapes):
        lines = []
        for sh in shapes:
            fill = f'0xFF{sh["fill"][1:]}' if sh.get('fill') and not sh.get('stroke') else 'null'
            stroke = f'0xFF{sh["stroke"][1:]}' if sh.get('stroke') else 'null'
            odd = ', evenOdd = true' if sh.get('evenodd') else ''
            lines.append(f'        Part("{d_of(sh)}", {fill}, {stroke}, {n(sh.get("width") or 0)}f{odd}),')
        return '\n'.join(lines)
    seasonal = ''.join(f'''
/** The owl's face dressed for {occasion.replace('-', ' ')}. */
val OwlFace{camel(occasion)}: ImageVector by lazy {{
    owl(
        "OwlFace{camel(occasion)}",
{parts(seasonal_shapes(occasion))}
    )
}}

/** The reading owl, with its book, dressed for {occasion.replace('-', ' ')}: sign-in. */
val OwlReading{camel(occasion)}: ImageVector by lazy {{
    owl(
        "OwlReading{camel(occasion)}",
{parts(reading_seasonal_shapes(occasion))}
    )
}}
''' for occasion in owl.SEASONAL)
    return f'''// Generated by scripts/build-owl.py from art/owl/owl.py: change the owl there and build.
package com.mcosta.mybooks.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The owl's face (no background): the icon's owl, used where the app shows it whole, as in the launch intro. */
val OwlFace: ImageVector by lazy {{
    owl(
        "OwlFace",
{parts(face)}
    )
}}

/** The reading owl, holding its open book: Libravio's mascot on empty screens and sign-in. */
val OwlReading: ImageVector by lazy {{
    owl(
        "OwlReading",
{parts(reading)}
    )
}}
{seasonal}
private class Part(val d: String, val fill: Long?, val stroke: Long?, val width: Float, val evenOdd: Boolean = false)

private fun owl(name: String, vararg parts: Part): ImageVector =
    ImageVector.Builder(name, 512.dp, 512.dp, 512f, 512f).apply {{
        for (p in parts) {{
            addPath(
                pathData = addPathNodes(p.d),
                pathFillType = if (p.evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
                fill = p.fill?.let {{ SolidColor(Color(it)) }},
                stroke = p.stroke?.let {{ SolidColor(Color(it)) }},
                strokeLineWidth = p.width,
                strokeLineCap = StrokeCap.Round,
            )
        }}
    }}.build()
'''


def typescript(face_svg, reading_svg, seasonal_svgs, reading_seasonal_svgs):
    seasonal = ''.join(f'  {occasion!r}: {text.strip()!r},\n' for occasion, text in seasonal_svgs.items())
    reading_seasonal = ''.join(f'  {occasion!r}: {text.strip()!r},\n' for occasion, text in reading_seasonal_svgs.items())
    return (f'// Generated by scripts/build-owl.py from art/owl/owl.py: change the owl there and build.\n\n'
            f'/** The owl\'s face (no background), as in the app\'s icon. */\n'
            f'export const OWL_FACE_SVG = {face_svg.strip()!r}\n\n'
            f'/** The reading owl with its open book: the mascot. */\n'
            f'export const OWL_READING_SVG = {reading_svg.strip()!r}\n\n'
            f'/** The owl\'s face dressed for each time of year, by occasion. */\n'
            f'export const OWL_FACE_SEASONAL_SVG = {{\n{seasonal}}} as const\n\n'
            f'/** The reading owl, with its book, dressed for each time of year: sign-in. */\n'
            f'export const OWL_READING_SEASONAL_SVG = {{\n{reading_seasonal}}} as const\n\n'
            f'/** An SVG as an image address, for <img src>. */\n'
            f'export const svgUrl = (svg: string): string => `data:image/svg+xml;charset=utf-8,${{encodeURIComponent(svg)}}`\n')


# ---------- PNG ----------

EDGE = os.environ.get('EDGE', r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe')


def png(svg_text, size, out):
    """[svg_text] drawn at size x size by headless Edge: a fixed-size picture at the top left, so the shot is exact."""
    data = base64.b64encode(svg_text.encode()).decode()
    if os.path.exists(out):
        os.remove(out)
    # Edge keeps its profile locked a while after the shot, and its launcher can return before the file is written.
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as tmp:
        page = os.path.join(tmp, 'p.html')
        with open(page, 'w', encoding='utf-8') as f:
            f.write(f'<!DOCTYPE html><html><body style="margin:0;background:transparent">'
                    f'<img src="data:image/svg+xml;base64,{data}" width="{size}" height="{size}" style="display:block"></body></html>')
        subprocess.run([EDGE, '--headless=new', '--hide-scrollbars', '--disable-gpu', f'--user-data-dir={os.path.join(tmp, "profile")}',
                        f'--window-size={size},{size}', '--default-background-color=00000000', f'--screenshot={out}',
                        'file:///' + page.replace(os.sep, '/')], capture_output=True, timeout=120)
        for _ in range(60):
            if os.path.exists(out) and os.path.getsize(out) > 0:
                break
            time.sleep(0.5)
    if not os.path.exists(out):
        sys.exit(f'Edge wrote no {out}')


# ---------- the files ----------

def text_outputs():
    face_t = svg(owl.FACE)
    reading = reading_shapes()
    reading_t = svg(reading)
    mono_t = mono_svg(owl.MONO_EARS, owl.MONO_BODY, owl.MONO_EYE_HOLES, owl.MONO_PUPILS)
    # The icon as people see it: the face, a little larger, on teal (as the chosen mockup).
    icon_shapes = [moved(sh, 1.04, -10, 20) for sh in owl.FACE]
    favicon = svg(icon_shapes, background=owl.TEAL, rounded=112)
    fg = vector([vpath(sh) for sh in around(owl.FACE, ADAPTIVE_SCALE, 54, 54)], ADAPTIVE, ADAPTIVE)
    mono = mono_vector(ADAPTIVE_SCALE, 54, ADAPTIVE, ADAPTIVE, '#FF000000')
    notification = mono_vector(11.5 / FACE_REACH, 12, 24, 24, '#FFFFFFFF')
    seasonal = {occasion: svg(seasonal_shapes(occasion)) for occasion in owl.SEASONAL}
    reading_seasonal = {occasion: svg(reading_seasonal_shapes(occasion)) for occasion in owl.SEASONAL}
    return {
        # The website's heading swaps its owl by date (docs/occasion.js).
        **{f'docs/owl-face-{occasion}.svg': text for occasion, text in seasonal.items()},
        'art/owl/owl-face.svg': face_t,
        'art/owl/owl-reading.svg': reading_t,
        'art/owl/owl-mono.svg': mono_t,
        'web/public/favicon.svg': favicon,
        'docs/favicon.svg': favicon,
        'docs/owl.svg': reading_t,
        'docs/owl-face.svg': face_t,
        # Square: iOS rounds its icons itself. CI renders it to AppIcon-1024.png (rsvg-convert).
        'iosApp/icon.svg': svg(icon_shapes, background=owl.TEAL),
        'androidApp/src/main/res/drawable/ic_launcher_foreground.xml': fg,
        'androidApp/src/main/res/drawable/ic_launcher_monochrome.xml': mono,
        'androidApp/src/main/res/drawable/ic_notification.xml': notification,
        'shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/components/OwlArt.kt': kotlin(owl.FACE, reading),
        'web/src/brand/owl.ts': typescript(face_t, reading_t, seasonal, reading_seasonal),
    }


def png_outputs():
    icon_shapes = [moved(sh, 1.04, -10, 20) for sh in owl.FACE]
    icon = svg(icon_shapes, background=owl.TEAL)
    maskable = svg(around(owl.FACE, MASKABLE_SCALE, 256, 256), background=owl.TEAL)
    return [(icon, 512, 'web/public/icon-512.png'), (icon, 192, 'web/public/icon-192.png'),
            (icon, 180, 'web/public/apple-touch-icon.png'), (maskable, 512, 'web/public/icon-maskable-512.png'),
            (icon, 512, 'store-listing/icon-512.png')]


def check():
    problems = []
    fg = around(owl.FACE, ADAPTIVE_SCALE, 54, 54)
    if radius(fg, 54, 54) > SAFE_RADIUS:
        problems.append(f'owlFitsTheSafeZone: the icon reaches {radius(fg, 54, 54):.1f} dp from the centre (limit {SAFE_RADIUS})')
    mk = around(owl.FACE, MASKABLE_SCALE, 256, 256)
    if radius(mk, 256, 256) > MASKABLE_RADIUS:
        problems.append(f'owlFitsTheSafeZone: the maskable icon reaches {radius(mk, 256, 256):.1f} px (limit {MASKABLE_RADIUS})')
    for rel, text in text_outputs().items():
        path = os.path.join(ROOT, rel)
        if not os.path.exists(path) or open(path, encoding='utf-8').read() != text:
            problems.append(f'outputsAreCurrent: {rel} is missing or out of date')
    for _, _, rel in png_outputs():
        if not os.path.exists(os.path.join(ROOT, rel)):
            problems.append(f'outputsAreCurrent: {rel} is missing')
    manifest = {}
    if os.path.exists(pictures.MANIFEST):
        with open(pictures.MANIFEST, encoding='utf-8') as f:
            manifest = json.load(f)
    problems += pictures.problems(ROOT, pictures.PICTURES, manifest)
    for p in problems:
        print(p)
    if problems:
        return 1
    print('OWL OK')
    return 0


def build():
    for rel, text in text_outputs().items():
        path = os.path.join(ROOT, rel)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, 'w', encoding='utf-8', newline='\n') as f:
            f.write(text)
    for svg_text, size, rel in png_outputs():
        png(svg_text, size, os.path.join(ROOT, rel))
    print('built')
    return 0


if __name__ == '__main__':
    sys.exit(check() if '--check' in sys.argv else build())
