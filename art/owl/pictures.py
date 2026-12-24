"""The 3D owl's pictures and clips: which there are, and a check that the ones in the repo are the current ones.

`python scripts/draw-owl.py` draws them from art/owl/3d (it needs Edge and npm) and writes art/owl/3d/pictures.json.
Different computers draw 3D slightly differently, so the check can't draw them again. It confirms instead that every
picture is the one that was drawn, from the model as it is now, whole, and inside the icons' safe areas.
Standard library only: CI runs it.
"""
import hashlib
import os
from collections import namedtuple

HERE = os.path.dirname(os.path.abspath(__file__))
MODEL = os.path.join(HERE, '3d')
MANIFEST = os.path.join(MODEL, 'pictures.json')
MODEL_FILES = ('owl3d.js', 'outfits.js', 'clips.js', 'draw.html', 'package-lock.json')

# What the owl dresses for; the ids are the same in every app.
OCCASIONS = ('christmas', 'three-kings', 'carnival', 'easter', 'winter', 'spring', 'summer', 'autumn', 'new-year',
             'freedom-day', 'workers-day', 'corpus-christi', 'portugal-day', 'assumption', 'republic-day', 'all-saints',
             'restoration-day', 'immaculate-conception')

# owl: 'face' or 'reading'. outfit: an occasion, or None for the plain owl. size: in px.
# kind: 'clear' (WebP, transparent around the owl), 'teal' (PNG without alpha, as the icon), 'maskable' (the same with
# a smaller owl), 'adaptive' (WebP, transparent, at Android's icon scale).
Picture = namedtuple('Picture', 'path owl outfit size kind')

PICTURES = [
    # The icons. Android's is at its sharpest size; the phone scales it down.
    Picture('androidApp/src/main/res/drawable-xxxhdpi/ic_launcher_foreground.webp', 'face', None, 432, 'adaptive'),
    Picture('iosApp/icon.png', 'face', None, 1024, 'teal'),
    Picture('web/public/icon-512.png', 'face', None, 512, 'teal'),
    Picture('web/public/icon-192.png', 'face', None, 192, 'teal'),
    Picture('web/public/apple-touch-icon.png', 'face', None, 180, 'teal'),
    Picture('web/public/icon-maskable-512.png', 'face', None, 512, 'maskable'),
    Picture('store-listing/icon-512.png', 'face', None, 512, 'teal'),
]


def dressed(path, owl, size):
    """The plain [owl] and all its outfits; {} in [path] stands for the outfit ('' for the plain owl)."""
    return [Picture(path.format('' if o is None else f'-{o}'), owl, o, size, 'clear') for o in (None, *OCCASIONS)]


# Android and iPhone: 96 dp on the sharpest phones; and a small face for the top bar, because Android shrinks a large
# picture roughly. Compose wants _ in the names.
for name, owl, size in (('owl_face', 'face', 384), ('owl_reading', 'reading', 384), ('owl_title', 'face', 128)):
    PICTURES += [p._replace(path=p.path.replace('-', '_'))
                 for p in dressed(f'shared/src/commonMain/composeResources/drawable/{name}{{}}.webp', owl, size)]

# The website, and the public pages (shown there at 44 and 64 px).
for owl in ('face', 'reading'):
    PICTURES += dressed(f'web/public/owl/{owl}{{}}.webp', owl, 384)
PICTURES += [*dressed('docs/owl-face{}.webp', 'face', 176), Picture('docs/owl.webp', 'reading', None, 256, 'clear')]

# The movements. A clip is one WebP holding its frames in a grid, 4 across, [size] px each. The apps show one of the
# [steps] every 40 ms: a frame, counted from 1, or 0 for the still picture. art/owl/3d/clips.js has the frames' poses.
Move = namedtuple('Move', 'owl size frames steps')
MOVES = {
    # Looks aside and back, then closes its eyes.
    'turn': Move('face', 264, 11, '1 2 3 4 5 6 7 8 8 8 8 8 8 7 6 5 4 3 2 1 0 0 0 9 10 11 11 10 9 0'),
    # A page turns, then it closes its eyes.
    'page': Move('reading', 288, 13, '1 2 3 4 5 6 7 8 9 10 0 0 0 0 0 0 0 0 0 0 0 0 11 12 13 13 12 11 0'),
    'hop': Move('face', 192, 27, '1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20 21 22 23 24 25 26 27 0'),
}
Clip = namedtuple('Clip', 'path move outfit')


def moved(folder):
    """Every clip, under [folder]: the opening's owl is always dressed, the reading owl may be, the hopping one never is."""
    outfits = {'turn': OCCASIONS, 'page': (None, *OCCASIONS), 'hop': (None,)}
    return [Clip(f'{folder}/{move}{f"-{o}" if o else ""}.webp', move, o) for move in MOVES for o in outfits[move]]


CLIPS = moved('shared/src/commonMain/composeResources/files/owl') + moved('web/public/owl')

# The apps' players. Each has the steps written in it: the check compares them with the ones above.
PLAYERS = ['shared/src/commonMain/kotlin/com/mcosta/mybooks/ui/components/OwlMotion.kt', 'web/src/brand/owlClips.ts']

# How far the owl may reach from the icon's centre, as a share of its size: launchers may crop the rest.
SAFE_REACH = {'adaptive': 33 / 108, 'maskable': 0.40}
MIN_EDGE = 2
ANDROID_BYTES = 1_000_000
ANDROID_BYTES_WITH_CLIPS = 6_000_000
WEB_CLIP_BYTES = 200_000


def model_hash():
    """The model's fingerprint, the same whether git wrote its files with LF or CRLF."""
    h = hashlib.sha256()
    for name in MODEL_FILES:
        with open(os.path.join(MODEL, name), 'rb') as f:
            h.update(f.read().replace(b'\r\n', b'\n'))
    return h.hexdigest()


def problems(root, pictures, manifest):
    """What is wrong with [pictures] under [root], given the [manifest] written when they were drawn."""
    if not pictures:
        return []
    found = []
    if manifest.get('model') != model_hash():
        found.append('the owls were drawn from an older model: run python scripts/draw-owl.py')
    android = 0
    for p in pictures:
        full = os.path.join(root, p.path)
        if not os.path.exists(full):
            found.append(f'{p.path} is missing')
            continue
        with open(full, 'rb') as f:
            data = f.read()
        if p.path.startswith('shared/'):
            android += len(data)
        entry = manifest.get('pictures', {}).get(p.path)
        if entry is None or entry['sha256'] != hashlib.sha256(data).hexdigest():
            found.append(f'{p.path} does not match the picture that was drawn')
            continue
        if entry['edge'] < MIN_EDGE:
            found.append(f'{p.path} is cut off at the edge')
        if entry['reach'] > SAFE_REACH.get(p.kind, 1):
            found.append(f'{p.path} reaches outside the safe area: {entry["reach"]:.3f}, limit {SAFE_REACH[p.kind]:.3f}')
    if android > ANDROID_BYTES:
        found.append(f'the pictures in shared/ are over 1 MB: {android} bytes')
    return found


def clip_problems(root, clips, players, manifest):
    """What is wrong with [clips] and with the steps in [players], under [root]. [problems] checks the model's age."""
    found = []
    # The pictures count too: together they are what the owl adds to the Android app.
    android = sum(os.path.getsize(os.path.join(root, path)) for path in manifest.get('pictures', {})
                  if path.startswith('shared/') and os.path.exists(os.path.join(root, path)))
    for c in clips:
        full = os.path.join(root, c.path)
        if not os.path.exists(full):
            found.append(f'{c.path} is missing')
            continue
        with open(full, 'rb') as f:
            data = f.read()
        if c.path.startswith('shared/'):
            android += len(data)
        entry = manifest.get('clips', {}).get(c.path)
        if entry is None or entry['sha256'] != hashlib.sha256(data).hexdigest():
            found.append(f'{c.path} does not match the clip that was drawn')
            continue
        if entry['edge'] < MIN_EDGE:
            found.append(f'{c.path} has a frame that is cut off at the edge')
        if c.path.startswith('web/') and len(data) > WEB_CLIP_BYTES:
            found.append(f'{c.path} is over 200 KB: {len(data)} bytes')
    if android > ANDROID_BYTES_WITH_CLIPS:
        found.append(f'the pictures and clips in shared/ are over 6 MB: {android} bytes')
    for path in players:
        with open(os.path.join(root, path), encoding='utf-8') as f:
            source = f.read()
        found += [f"{path} does not play '{name}' with the steps in art/owl/pictures.py"
                  for name, move in MOVES.items() if move.steps not in source]
    return found
