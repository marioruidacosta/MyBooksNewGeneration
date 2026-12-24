"""The check on the 3D owl's pictures. Run: python -m unittest discover -s art/owl"""
import hashlib
import os
import re
import tempfile
import unittest

import pictures
from pictures import Picture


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


if __name__ == '__main__':
    unittest.main()
