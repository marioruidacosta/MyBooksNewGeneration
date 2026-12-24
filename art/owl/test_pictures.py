"""The check on the 3D owl's pictures and clips. Run: python -m unittest discover -s art/owl"""
import hashlib
import os
import re
import tempfile
import unittest

import pictures
from pictures import Clip, Picture


class PicturesTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = folder.name

    def drawn(self, path, data=b'an owl', kind='clear', reach=0.3, edge=20, model=None):
        """A picture on disk, and the row and manifest that go with it."""
        full = os.path.join(self.root, path)
        os.makedirs(os.path.dirname(full), exist_ok=True)
        with open(full, 'wb') as f:
            f.write(data)
        entry = {'sha256': hashlib.sha256(data).hexdigest(), 'reach': reach, 'edge': edge}
        return ([Picture(path, 'face', None, 384, kind)],
                {'model': model or pictures.model_hash(), 'pictures': {path: entry}})

    def assertOneProblem(self, found, words):
        self.assertEqual(1, len(found), found)
        self.assertIn(words, found[0])

    def test_everything_current_gives_no_problem(self):
        self.assertEqual([], pictures.problems(self.root, *self.drawn('web/a.webp')))

    def test_a_picture_from_an_older_model_is_reported(self):
        self.assertOneProblem(pictures.problems(self.root, *self.drawn('web/a.webp', model='old')), 'drawn from an older model')

    def test_a_changed_or_missing_picture_is_reported(self):
        rows, manifest = self.drawn('web/a.webp')
        with open(os.path.join(self.root, 'web/a.webp'), 'wb') as f:
            f.write(b'another owl')
        self.assertOneProblem(pictures.problems(self.root, rows, manifest), 'does not match')
        os.remove(os.path.join(self.root, 'web/a.webp'))
        self.assertOneProblem(pictures.problems(self.root, rows, manifest), 'is missing')

    def test_a_cut_off_picture_is_reported(self):
        self.assertOneProblem(pictures.problems(self.root, *self.drawn('web/a.webp', edge=1)), 'cut off at the edge')
        self.assertEqual([], pictures.problems(self.root, *self.drawn('web/a.webp', edge=2)))

    def test_an_icon_outside_the_safe_area_is_reported(self):
        for kind, limit in (('adaptive', 33 / 108), ('maskable', 0.40)):
            with self.subTest(kind):
                self.assertOneProblem(pictures.problems(self.root, *self.drawn('web/a.png', kind=kind, reach=limit + 0.001)),
                                      'outside the safe area')
                self.assertEqual([], pictures.problems(self.root, *self.drawn('web/a.png', kind=kind, reach=limit)))

    def test_the_android_pictures_stay_under_one_megabyte(self):
        self.assertOneProblem(pictures.problems(self.root, *self.drawn('shared/a.webp', data=b'x' * 1_000_001)), 'over 1 MB')
        self.assertEqual([], pictures.problems(self.root, *self.drawn('shared/a.webp', data=b'x' * 1_000_000)))

    def test_every_occasion_has_an_outfit(self):
        with open(os.path.join(pictures.MODEL, 'outfits.js'), encoding='utf-8') as f:
            outfits = f.read().split('export const OUTFITS = {', 1)[1]
        self.assertEqual(list(pictures.OCCASIONS), re.findall(r"^  '?([a-z-]+)'?: \{", outfits, re.M))


class ClipsTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = folder.name

    def put(self, path, data):
        full = os.path.join(self.root, path)
        os.makedirs(os.path.dirname(full), exist_ok=True)
        with open(full, 'wb') as f:
            f.write(data)

    def drawn(self, path, data=b'a clip', edge=20):
        """A clip on disk, and the row and manifest that go with it."""
        self.put(path, data)
        entry = {'sha256': hashlib.sha256(data).hexdigest(), 'edge': edge}
        return [Clip(path, 'page', None)], {'model': pictures.model_hash(), 'pictures': {}, 'clips': {path: entry}}

    def problems(self, drawn, players=()):
        clips, manifest = drawn
        return pictures.clip_problems(self.root, clips, players, manifest)

    def assertOneProblem(self, found, *words):
        self.assertEqual(1, len(found), found)
        for word in words:
            self.assertIn(word, found[0])

    def test_there_is_a_clip_for_every_owl_that_moves(self):
        clips = pictures.moved('x')
        paths = [c.path for c in clips]
        self.assertEqual(38, len(set(paths)))
        self.assertEqual(38, len(paths))
        for name in ('turn-winter', 'page', 'page-winter', 'hop'):
            self.assertIn(f'x/{name}.webp', paths)
        for name in ('turn', 'hop-winter'):
            self.assertNotIn(f'x/{name}.webp', paths)
        self.assertIn(Clip('x/turn-winter.webp', 'turn', 'winter'), clips)

    def test_a_moves_steps_use_each_of_its_frames_and_end_on_the_still_owl(self):
        for name, move in pictures.MOVES.items():
            with self.subTest(name):
                steps = [int(s) for s in move.steps.split(' ')]
                self.assertEqual(set(range(move.frames + 1)), set(steps))
                self.assertEqual(0, steps[-1])

    def test_the_turn_ends_before_the_opening_fades(self):
        # It starts at most 1,200 ms after the owl appears; the opening fades at 2,500.
        self.assertLessEqual(1200 + 40 * len(pictures.MOVES['turn'].steps.split(' ')), 2500)

    def test_a_missing_changed_or_cut_off_clip_is_reported(self):
        self.assertEqual([], self.problems(self.drawn('web/a.webp')))
        self.assertEqual([], self.problems(self.drawn('web/a.webp', edge=pictures.MIN_EDGE)))
        self.assertOneProblem(self.problems(self.drawn('web/a.webp', edge=pictures.MIN_EDGE - 1)), 'web/a.webp', 'cut off')
        drawn = self.drawn('web/a.webp')
        self.put('web/a.webp', b'another clip')
        self.assertOneProblem(self.problems(drawn), 'web/a.webp', 'does not match')
        os.remove(os.path.join(self.root, 'web/a.webp'))
        self.assertOneProblem(self.problems(drawn), 'web/a.webp', 'is missing')

    def test_a_website_clip_over_200_kb_is_reported(self):
        self.assertEqual([], self.problems(self.drawn('web/a.webp', b'x' * 200_000)))
        self.assertOneProblem(self.problems(self.drawn('web/a.webp', b'x' * 200_001)), 'web/a.webp', '200 KB')

    def test_the_apps_pictures_and_clips_stay_under_six_megabytes(self):
        self.put('shared/still.webp', b'x' * 1_000_000)
        for size, fits in ((5_000_000, True), (5_000_001, False)):
            clips, manifest = self.drawn('shared/a.webp', b'x' * size)
            manifest['pictures']['shared/still.webp'] = {}
            found = self.problems((clips, manifest))
            if fits:
                self.assertEqual([], found)
            else:
                self.assertOneProblem(found, 'over 6 MB')

    def test_a_player_with_other_steps_is_reported(self):
        steps = {name: move.steps for name, move in pictures.MOVES.items()}
        self.put('app/Player.kt', '\n'.join(steps.values()).encode())
        self.assertEqual([], self.problems(([], {}), ['app/Player.kt']))
        steps['page'] = steps['page'].replace('10 0', '9 0')
        self.put('app/Player.kt', '\n'.join(steps.values()).encode())
        self.assertOneProblem(self.problems(([], {}), ['app/Player.kt']), 'app/Player.kt', 'page')


if __name__ == '__main__':
    unittest.main()
