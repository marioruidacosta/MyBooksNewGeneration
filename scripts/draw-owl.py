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
            if self.path == '/jobs':
                return self.answer(json.dumps([dict(zip(('owl', 'outfit', 'size', 'kind'), j)) for j in jobs]).encode())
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
            if url.path in ('/done', '/failed'):
                finished.set()

    server = http.server.ThreadingHTTPServer(('127.0.0.1', 0), Handler)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as profile:
        edge = subprocess.Popen([EDGE, '--headless=new', '--no-first-run', '--enable-unsafe-swiftshader', '--use-angle=swiftshader',
                                 f'--user-data-dir={profile}', '--remote-debugging-port=0',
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


def page(folder, names):
    """A page with the owls [names] ('plain' or occasions), to look at."""
    os.makedirs(folder, exist_ok=True)
    wanted = [Picture(f'{owl}-{name}.webp', owl, None if name == 'plain' else name, 384, 'clear') for name in names for owl in ('face', 'reading')]
    figures = []
    for p, d in zip(wanted, draw(wanted)):
        with open(os.path.join(folder, p.path), 'wb') as f:
            f.write(d['bytes'])
        figures.append(f'<figure><img src="{p.path}" alt=""><figcaption>{p.owl} {p.outfit or "plain"}, edge {d["edge"]}, {len(d["bytes"]) // 1024} KB</figcaption></figure>')
    with open(os.path.join(folder, 'owls.html'), 'w', encoding='utf-8', newline='\n') as f:
        f.write('<!DOCTYPE html><meta charset="utf-8"><title>The owls</title><style>body{background:#FBF7F0;font:14px sans-serif}figure{display:inline-block;margin:8px}</style>' + ''.join(figures))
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
