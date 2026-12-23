"""Draws the 3D owl's pictures from the model in art/owl/3d, with headless Edge on this computer.

    python scripts/draw-owl.py                  draws every picture in art/owl/pictures.py
    python scripts/draw-owl.py --only PREFIX    only those whose path starts with PREFIX (the model must be unchanged)
    python scripts/draw-owl.py --page DIR       a page with every owl and outfit, to look at; changes nothing else

The model is drawn with three.js, installed in art/owl/3d on the first run and never part of an app. The flat icons
come from scripts/build-owl.py, whose --check also checks these pictures. Set EDGE to use another Chromium browser.
"""
import argparse
import hashlib
import http.server
import importlib.util
import json
import os
import shutil
import struct
import subprocess
import sys
import tempfile
import threading
import urllib.parse
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, 'art', 'owl'))
import pictures  # noqa: E402
from pictures import OCCASIONS, PICTURES, Picture  # noqa: E402

EDGE = os.environ.get('EDGE', r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe')
LIMIT_S = 600


def rgb_png(width, height, rgb):
    """[rgb] (3 bytes a pixel) as a PNG with no alpha channel, which app icons may not have."""
    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))
    # Each row says how it is written: here, the difference from the row above, which packs shading well.
    rows, above = [], bytes(width * 3)
    for y in range(height):
        row = rgb[y * width * 3:(y + 1) * width * 3]
        rows.append(b'\x02' + bytes((a - b) & 255 for a, b in zip(row, above)))
        above = row
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', width, height, 8, 2, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(b''.join(rows), 9)) + chunk(b'IEND', b''))


def draw(wanted):
    """Draws [wanted], a list of Picture: for each, its file's bytes, and the owl's reach and edge in it."""
    if not os.path.isdir(os.path.join(pictures.MODEL, 'node_modules', 'three')):
        subprocess.run([shutil.which('npm'), 'ci', '--ignore-scripts', '--no-audit', '--no-fund'], cwd=pictures.MODEL, check=True,
                       env={**os.environ, 'NODE_USE_SYSTEM_CA': '1'})
    # The same owl can be in several places: drawn once.
    jobs = list(dict.fromkeys((p.owl, p.outfit, p.size, p.kind) for p in wanted))
    queue = iter(enumerate(jobs))
    drawn, failure, finished = {}, [], threading.Event()

    class Handler(http.server.SimpleHTTPRequestHandler):
        # Windows' registry can call .js something else, and then the browser refuses to run it.
        extensions_map = {**http.server.SimpleHTTPRequestHandler.extensions_map, '.js': 'text/javascript'}

        def __init__(self, *args):
            super().__init__(*args, directory=pictures.MODEL)

        def log_message(self, *args):
            pass

        def answer(self, body=b''):
            self.send_response(200)
            self.send_header('Content-Length', str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def do_GET(self):
            if self.path == '/next':
                i, job = next(queue, (None, None))
                return self.answer(json.dumps(job and dict(zip(('id', 'owl', 'outfit', 'size', 'kind'), (i, *job)))).encode())
            super().do_GET()

        def do_POST(self):
            body = self.rfile.read(int(self.headers.get('Content-Length', 0)))
            url = urllib.parse.urlparse(self.path)
            if url.path == '/picture':
                asked = dict(urllib.parse.parse_qsl(url.query))
                job = jobs[int(asked['job'])]
                drawn[job] = {'bytes': body, 'reach': round(float(asked['reach']), 4), 'edge': int(asked['edge'])}
                print(f'  {len(drawn)}/{len(jobs)} {job[0]} {job[1] or "plain"} {job[2]} px', flush=True)
            elif url.path == '/failed':
                failure.append(body.decode())
            self.answer()
            if failure or len(drawn) == len(jobs):
                finished.set()

    server = http.server.ThreadingHTTPServer(('127.0.0.1', 0), Handler)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as profile:
        # With the graphics card if there is one, else in software (slower, the same picture to the eye).
        edge = subprocess.Popen([EDGE, '--headless=new', '--no-first-run', '--enable-gpu', '--ignore-gpu-blocklist',
                                 '--enable-unsafe-swiftshader', f'--user-data-dir={profile}', '--remote-debugging-port=0',
                                 f'http://127.0.0.1:{server.server_port}/draw.html'],
                                stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        in_time = finished.wait(LIMIT_S)
        # Only the browser started here, with its own helper processes.
        if os.name == 'nt':
            subprocess.run(['taskkill', '/T', '/F', '/PID', str(edge.pid)], capture_output=True)
        else:
            edge.terminate()
        edge.wait()
    server.shutdown()
    if failure or not in_time:
        sys.exit(failure[0] if failure else f'Edge drew {len(drawn)} of {len(jobs)} pictures in {LIMIT_S} seconds')
    for (_, _, size, kind), d in drawn.items():
        if kind in ('teal', 'maskable'):
            d['bytes'] = rgb_png(size, size, d['bytes'])
    return [drawn[p.owl, p.outfit, p.size, p.kind] for p in wanted]


def write(only):
    """Draws the pictures the repo keeps, and the manifest the check reads."""
    manifest = {'model': pictures.model_hash(), 'pictures': {}}
    if only and os.path.exists(pictures.MANIFEST):
        with open(pictures.MANIFEST, encoding='utf-8') as f:
            before = json.load(f)
        if before['model'] != manifest['model']:
            sys.exit('The model changed since the other pictures were drawn: run without --only.')
        paths = {p.path for p in PICTURES}
        manifest['pictures'] = {path: e for path, e in before['pictures'].items() if path in paths}
    wanted = [p for p in PICTURES if p.path.startswith(only)]
    for p, d in zip(wanted, draw(wanted)):
        full = os.path.join(ROOT, p.path)
        os.makedirs(os.path.dirname(full), exist_ok=True)
        with open(full, 'wb') as f:
            f.write(d['bytes'])
        manifest['pictures'][p.path] = {'sha256': hashlib.sha256(d['bytes']).hexdigest(), 'reach': d['reach'], 'edge': d['edge']}
    with open(pictures.MANIFEST, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(manifest, f, indent=1, sort_keys=True)
        f.write('\n')
    print(f'drew {len(wanted)} pictures')


PAGE = """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>The owls in 3D</title>
<style>
body { margin: 0; padding: 24px; background: #fbf9f4; color: #2a2521; font: 16px/1.5 system-ui, sans-serif; }
h2 { margin: 40px 0 8px; font-size: 20px; }
.big, .icons { display: flex; flex-wrap: wrap; gap: 12px; align-items: end; }
.owl { display: flex; flex-wrap: wrap; gap: 24px; align-items: center; }
.themes { display: grid; gap: 8px; }
.theme { display: flex; align-items: center; gap: 14px; padding: 12px 16px; border: 1px solid #0002; border-radius: 12px; }
.light { background: #fbf9f4; } .sepia { background: #f3e9d2; } .dark { background: #1a1a1a; }
figure { margin: 0; text-align: center; font-size: 13px; }
.safe { position: relative; display: inline-block; background: #1f5f5b; width: 216px; height: 216px; }
.safe img { width: 216px; } .safe::after { content: ""; position: absolute; inset: calc(50% - 66px); border: 1px dashed #fff; border-radius: 50%; }
</style>
</head>
<body>
<h1>The owls in 3D</h1>
<p>Each owl large, then at its real size on the app's light, sepia and dark backgrounds: today's flat owl first, the new one after it.</p>
"""


def page(folder, names):
    """A page with the owls [names] ('plain' or occasions) beside today's flat ones, and the icon, to look at."""
    spec = importlib.util.spec_from_file_location('build_owl', os.path.join(ROOT, 'scripts', 'build-owl.py'))
    flat = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(flat)
    os.makedirs(folder, exist_ok=True)

    def save(name, data):
        with open(os.path.join(folder, name), 'wb') as f:
            f.write(data)

    wanted = [Picture(f'{owl}-{name}.webp', owl, None if name == 'plain' else name, 384, 'clear') for name in names for owl in ('face', 'reading')]
    icons = [Picture('icon.png', 'face', None, 512, 'teal'), Picture('icon-maskable.png', 'face', None, 512, 'maskable'),
             Picture('icon-android.webp', 'face', None, 432, 'adaptive')]
    plain = {}
    for p, d in zip(wanted + icons, draw(wanted + icons)):
        if d['edge'] < pictures.MIN_EDGE:
            sys.exit(f'{p.path} is cut off at the edge')
        if p.kind == 'clear' and p.outfit is None:
            plain[p.owl] = d['bytes']
        elif d['bytes'] == plain.get(p.owl):
            sys.exit(f'{p.path} looks just like the plain owl')
        save(p.path, d['bytes'])
    html = [PAGE]
    for name in names:
        shapes = (flat.owl.FACE, flat.reading_shapes()) if name == 'plain' else (flat.seasonal_shapes(name), flat.reading_seasonal_shapes(name))
        for owl, sh in zip(('face', 'reading'), shapes):
            save(f'flat-{owl}-{name}.svg', flat.svg(sh).encode())
        img = lambda file, size: f'<img src="{file}" width="{size}" height="{size}" alt="">'
        html.append(f'<h2>{name.replace("-", " ").capitalize()}</h2><div class="owl"><div class="big">{img(f"face-{name}.webp", 260)}{img(f"reading-{name}.webp", 260)}</div><div class="themes">')
        for theme in ('light', 'sepia', 'dark'):
            html.append(f'<div class="theme {theme}">' + ''.join(img(f, s) for f, s in (
                (f'flat-face-{name}.svg', 32), (f'face-{name}.webp', 32), (f'flat-face-{name}.svg', 88), (f'face-{name}.webp', 88),
                (f'flat-reading-{name}.svg', 96), (f'reading-{name}.webp', 96))) + '</div>')
        html.append('</div></div>')
    shutil.copy(os.path.join(ROOT, 'web', 'public', 'icon-512.png'), os.path.join(folder, 'icon-today.png'))
    html.append('<h2>The app icon</h2><div class="icons">')
    for file, words, style in (('icon-today.png', 'Today', 'border-radius:22%'), ('icon.png', 'New: iPhone, installed website', 'border-radius:22%'),
                               ('icon.png', 'New: the store', ''), ('icon-maskable.png', 'New: website icon cut to a circle', 'border-radius:50%')):
        html.append(f'<figure><img src="{file}" width="180" height="180" style="{style}" alt=""><figcaption>{words}</figcaption></figure>')
    for size in (48, 96):
        html.append(f'<figure><img src="icon.png" width="{size}" height="{size}" style="border-radius:22%" alt=""><figcaption>{size} px</figcaption></figure>')
    html.append('<figure><span class="safe"><img src="icon-android.webp" alt=""></span><figcaption>New: Android; the circle is what every phone shows</figcaption></figure></div></body></html>')
    save('owls.html', '\n'.join(html).encode())
    print(f'wrote {os.path.join(folder, "owls.html")}')


if __name__ == '__main__':
    args = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    args.add_argument('--only', default='', metavar='PREFIX')
    args.add_argument('--page', metavar='DIR')
    args.add_argument('--owls', default='', help='with --page: only these outfits, comma-separated ("plain" for none)')
    a = args.parse_args()
    if a.page:
        page(a.page, a.owls.split(',') if a.owls else ['plain', *OCCASIONS])
    else:
        write(a.only)
