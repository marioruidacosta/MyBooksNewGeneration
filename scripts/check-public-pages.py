"""Checks what the public sees (the website's pages, the Play listing) before it is published:
no personal address, and no placeholder left to fill in.

    python scripts/check-public-pages.py

Prints each hit as file:line and exits 1, or prints PUBLIC PAGES OK.
"""
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
# The developer's own address stays off public pages; APP_EMAIL_HERE waits for the app's address.
FORBIDDEN = ('mario.rui.dacosta', 'APP_EMAIL_HERE')
# docs/ is the website (GitHub Pages); docs/superpowers holds design notes, not pages.
FILES = sorted([*ROOT.glob('docs/*.html'), *ROOT.glob('docs/*.md'), *ROOT.glob('store-listing/**/*.md'),
                *ROOT.glob('store-listing/**/*.html')])


def main() -> int:
    hits = []
    for path in FILES:
        for number, line in enumerate(path.read_text(encoding='utf-8').splitlines(), 1):
            for word in FORBIDDEN:
                if word in line:
                    hits.append(f'{path.relative_to(ROOT).as_posix()}:{number}: {word}')
    for hit in hits:
        print(hit)
    if hits:
        return 1
    print('PUBLIC PAGES OK')
    return 0


if __name__ == '__main__':
    sys.exit(main())
