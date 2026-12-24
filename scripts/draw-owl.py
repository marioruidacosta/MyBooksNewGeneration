"""Draws the 3D owl's pictures and clips from the model in art/owl/3d, with headless Edge on this computer.

    python scripts/draw-owl.py                  draws every picture and clip in art/owl/pictures.py
    python scripts/draw-owl.py --only PREFIX    only those whose path starts with PREFIX (the model must be unchanged)
    python scripts/draw-owl.py --page DIR       a page with every owl and outfit, to look at; changes nothing else
    python scripts/draw-owl.py --clips DIR      the same for the movements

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
from collections import namedtuple

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, 'art', 'owl'))
import pictures  # noqa: E402
from pictures import CLIPS, MOVES, OCCASIONS, PICTURES, Clip, Picture  # noqa: E402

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


Job = namedtuple('Job', 'owl outfit size kind move frames')


def job_for(p):
    if isinstance(p, Clip):
        m = MOVES[p.move]
        return Job(m.owl, p.outfit, m.size, 'clear', p.move, m.frames)
    return Job(p.owl, p.outfit, p.size, p.kind, None, None)


def draw(wanted):
    """Draws [wanted], a list of Picture and Clip: for each, its file's bytes, and the owl's reach and edge in it."""
    if not os.path.isdir(os.path.join(pictures.MODEL, 'node_modules', 'three')):
        subprocess.run([shutil.which('npm'), 'ci', '--ignore-scripts', '--no-audit', '--no-fund'], cwd=pictures.MODEL, check=True,
                       env={**os.environ, 'NODE_USE_SYSTEM_CA': '1'})
    # The same owl can be in several places: drawn once.
    jobs = list(dict.fromkeys(job_for(p) for p in wanted))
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
                return self.answer(json.dumps(job and {'id': i, **job._asdict()}).encode())
            super().do_GET()

        def do_POST(self):
            body = self.rfile.read(int(self.headers.get('Content-Length', 0)))
            url = urllib.parse.urlparse(self.path)
            if url.path == '/picture':
                asked = dict(urllib.parse.parse_qsl(url.query))
                job = jobs[int(asked['job'])]
                drawn[job] = {'bytes': body, 'reach': round(float(asked['reach']), 4), 'edge': int(asked['edge'])}
                print(f'  {len(drawn)}/{len(jobs)} {job.move or job.owl} {job.outfit or "plain"} {job.size} px', flush=True)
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
    for job, d in drawn.items():
        if job.kind in ('teal', 'maskable'):
            d['bytes'] = rgb_png(job.size, job.size, d['bytes'])
    return [drawn[job_for(p)] for p in wanted]


def write(only):
    """Draws the pictures and clips the repo keeps, and the manifest the check reads."""
    manifest = {'model': pictures.model_hash(), 'pictures': {}, 'clips': {}}
    if only and os.path.exists(pictures.MANIFEST):
        with open(pictures.MANIFEST, encoding='utf-8') as f:
            before = json.load(f)
        if before['model'] != manifest['model']:
            sys.exit('The model changed since the other pictures were drawn: run without --only.')
        for key, rows in (('pictures', PICTURES), ('clips', CLIPS)):
            paths = {p.path for p in rows}
            manifest[key] = {path: e for path, e in before.get(key, {}).items() if path in paths}
    wanted = [p for p in PICTURES + CLIPS if p.path.startswith(only)]
    for p, d in zip(wanted, draw(wanted)):
        full = os.path.join(ROOT, p.path)
        os.makedirs(os.path.dirname(full), exist_ok=True)
        with open(full, 'wb') as f:
            f.write(d['bytes'])
        entry = {'sha256': hashlib.sha256(d['bytes']).hexdigest(), 'edge': d['edge']}
        if isinstance(p, Clip):
            manifest['clips'][p.path] = entry
        else:
            manifest['pictures'][p.path] = {**entry, 'reach': d['reach']}
    with open(pictures.MANIFEST, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(manifest, f, indent=1, sort_keys=True)
        f.write('\n')
    print(f'drew {len(wanted)} pictures and clips')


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
<p>Each owl large, then at its real size on the app's light, sepia and dark backgrounds.</p>
"""


def page(folder, names):
    """A page with the owls [names] ('plain' or occasions) and the icon, to look at."""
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
        img = lambda file, size: f'<img src="{file}" width="{size}" height="{size}" alt="">'
        html.append(f'<h2>{name.replace("-", " ").capitalize()}</h2><div class="owl"><div class="big">{img(f"face-{name}.webp", 260)}{img(f"reading-{name}.webp", 260)}</div><div class="themes">')
        for theme in ('light', 'sepia', 'dark'):
            html.append(f'<div class="theme {theme}">' + ''.join(img(f, s) for f, s in (
                (f'face-{name}.webp', 32), (f'face-{name}.webp', 88), (f'reading-{name}.webp', 96))) + '</div>')
        html.append('</div></div>')
    html.append('<h2>The app icon</h2><div class="icons">')
    for file, words, style in (('icon.png', 'iPhone, installed website', 'border-radius:22%'), ('icon.png', 'The store', ''),
                               ('icon-maskable.png', 'Website icon cut to a circle', 'border-radius:50%')):
        html.append(f'<figure><img src="{file}" width="180" height="180" style="{style}" alt=""><figcaption>{words}</figcaption></figure>')
    for size in (48, 96):
        html.append(f'<figure><img src="icon.png" width="{size}" height="{size}" style="border-radius:22%" alt=""><figcaption>{size} px</figcaption></figure>')
    html.append('<figure><span class="safe"><img src="icon-android.webp" alt=""></span><figcaption>Android; the circle is what every phone shows</figcaption></figure></div></body></html>')
    save('owls.html', '\n'.join(html).encode())
    print(f'wrote {os.path.join(folder, "owls.html")}')


CLIPS_PAGE = """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>The owls, moving</title>
<style>
body { margin: 0; padding: 24px; background: #fbf9f4; color: #2a2521; font: 16px/1.5 system-ui, sans-serif; }
h2 { margin: 40px 0 4px; font-size: 22px; }
section { padding: 12px 0; border-top: 1px solid #0002; }
section header { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; margin-bottom: 8px; }
h3 { margin: 0; font-size: 16px; } small { color: #6b625a; }
.row { display: flex; flex-wrap: wrap; gap: 12px; align-items: stretch; }
.theme { display: flex; flex-wrap: wrap; align-items: center; gap: 14px; padding: 12px 16px; border: 1px solid #0002; border-radius: 12px; }
.light { background: #fbf9f4; } .sepia { background: #f3e9d2; } .dark { background: #1a1a1a; }
i { display: block; background-repeat: no-repeat; }
button { font: inherit; padding: 6px 14px; border: 0; border-radius: 99px; background: #1f5f5b; color: #fff; cursor: pointer; }
button:focus-visible { outline: 3px solid #c99a2e; outline-offset: 2px; }
nav { position: sticky; top: 0; z-index: 1; padding: 10px 0; background: #fbf9f4; }
</style>
</head>
<body>
<h1>The owls, moving</h1>
"""

# Plays a row's owls as the apps will: the still picture, then one step every 40 ms.
CLIPS_SCRIPT = """
const run = {}
function show(owl, frame, { grid, still, rows }) {
  owl.style.backgroundImage = `url(${frame ? grid : still})`
  owl.style.backgroundSize = frame ? `400% ${rows * 100}%` : '100%'
  owl.style.backgroundPosition = frame ? `${(frame - 1) % 4 / 3 * 100}% ${Math.floor((frame - 1) / 4) / (rows - 1) * 100}%` : '0 0'
}
function play(section) {
  const move = MOVES[section.dataset.move], owls = section.querySelectorAll('i')
  const files = { grid: section.dataset.grid, still: section.dataset.still, rows: move.rows }
  cancelAnimationFrame(run[files.grid])
  const began = performance.now()
  let last
  const tick = (now) => {
    const ms = now - began - move.start, turn = move.steps.length * 40 + move.pause
    const n = Math.floor(ms / turn)
    if (n >= move.plays) return
    const frame = ms < 0 ? 0 : move.steps[Math.floor(ms % turn / 40)] ?? 0
    if (frame !== last) owls.forEach((owl) => show(owl, last = frame, files))
    run[files.grid] = requestAnimationFrame(tick)
  }
  run[files.grid] = requestAnimationFrame(tick)
}
const sections = document.querySelectorAll('section')
for (const s of sections) {
  new Image().src = s.dataset.grid
  s.querySelectorAll('i').forEach((owl) => show(owl, 0, { still: s.dataset.still }))
  s.querySelector('button').onclick = () => play(s)
}
document.querySelector('#all').onclick = () => sections.forEach(play)
// Each row also plays when it scrolls into view, unless this computer asks for less motion.
const seen = new IntersectionObserver((rows) => rows.forEach((r) => r.isIntersecting && play(r.target)), { threshold: 0.6 })
if (!matchMedia('(prefers-reduced-motion: reduce)').matches) sections.forEach((s) => seen.observe(s))
"""

# For each movement: its title, where it is, the owl's size there, when it starts (ms), its plays and the pause between.
SHOWN = {
    'turn': ('When the app opens', 'The owl looks aside, turns back to you and blinks, while the name appears.', 88, 600, 1, 0),
    'page': ('Sign-in and empty screens', 'A page turns, then the owl blinks. Three times, 6 seconds apart; then it rests.', 96, 0, 3, 6000),
    'hop': ('A completed challenge', 'One hop, beside "Challenge complete!".', 64, 400, 1, 0),
}


def clips_page(folder):
    """A page that plays every clip as the apps will, to look at."""
    os.makedirs(folder, exist_ok=True)
    clips = pictures.moved('.')
    stills = {(owl, o): Picture(f'{owl}-{o or "plain"}.webp', owl, o, 384, 'clear') for owl, o in ((MOVES[c.move].owl, c.outfit) for c in clips)}
    wanted, sizes, wrong = [*stills.values(), *clips], {}, []
    for p, d in zip(wanted, draw(wanted)):
        with open(os.path.join(folder, p.path), 'wb') as f:
            f.write(d['bytes'])
        if isinstance(p, Clip):
            sizes[p] = len(d['bytes'])
            print(f'{p.path[2:]:36} {sizes[p] / 1000:6.1f} KB  edge {d["edge"]}')
            if d['edge'] < pictures.MIN_EDGE:
                wrong.append(f'{p.path} has a frame that is cut off at the edge')
            if sizes[p] > pictures.WEB_CLIP_BYTES:
                wrong.append(f'{p.path} is over 200 KB')
    total = f'{len(clips)} clips, {sum(sizes.values()) / 1000:,.0f} KB together'
    html = [CLIPS_PAGE, f'<p>{total}.</p><nav><button id="all">Play all again</button></nav>']
    for name, (title, words, px, _, _, _) in SHOWN.items():
        html.append(f'<h2>{title}</h2><p>{words}</p>')
        for c in (c for c in clips if c.move == name):
            owl = lambda size: f'<i style="width:{size}px;height:{size}px"></i>'
            still = stills[MOVES[name].owl, c.outfit].path
            html.append(f'<section data-move="{name}" data-grid="{c.path[2:]}" data-still="{still}"><header>'
                        f'<h3>{(c.outfit or "plain").replace("-", " ").capitalize()}</h3><small>{sizes[c] / 1000:.0f} KB</small>'
                        '<button>Play again</button></header><div class="row">'
                        + ''.join(f'<div class="theme {theme}">{owl(260)}{owl(px)}</div>' for theme in ('light', 'sepia', 'dark'))
                        + '</div></section>')
    moves = {name: {'steps': [int(s) for s in m.steps.split(' ')], 'rows': (m.frames + 3) // 4,
                    **dict(zip(('start', 'plays', 'pause'), SHOWN[name][3:]))} for name, m in MOVES.items()}
    html.append(f'<script>\nconst MOVES = {json.dumps(moves)}{CLIPS_SCRIPT}</script></body></html>')
    with open(os.path.join(folder, 'clips.html'), 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(html))
    print(f'{total}\nwrote {os.path.join(folder, "clips.html")}')
    if wrong:
        sys.exit('\n'.join(wrong))


if __name__ == '__main__':
    args = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    args.add_argument('--only', default='', metavar='PREFIX')
    args.add_argument('--page', metavar='DIR')
    args.add_argument('--clips', metavar='DIR')
    args.add_argument('--owls', default='', help='with --page: only these outfits, comma-separated ("plain" for none)')
    a = args.parse_args()
    if a.page:
        page(a.page, a.owls.split(',') if a.owls else ['plain', *OCCASIONS])
    elif a.clips:
        clips_page(a.clips)
    else:
        write(a.only)
