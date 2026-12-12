"""Checks what the public sees (the website's pages, the Play listing) before it is published:
no personal or old address, no placeholder left to fill in, the app's current name on the pages, and no promise of
use without an account (one is required).

    python scripts/check-public-pages.py

Prints each hit as file:line and exits 1, or prints PUBLIC PAGES OK.
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
# APP_EMAIL_HERE waits for the app's address; the app's old addresses are gone: Shelfie's, then libravio.app@gmail.com
# (locked by Google on 2026-12-12). The contact is now the developer's own address, by the developer's choice.
FORBIDDEN = ('libravio.app@gmail', 'APP_EMAIL_HERE', 'shelfiethebooklibrarymanager')
# The app is Libravio on the website's pages: "MyBooks" may only stay in the site's address and the Android app id.
OLD_NAME = re.compile(r'MyBooks(?!NewGeneration)')
# The Android app requires an account (like the website): no text may promise use without one, or call it optional.
NO_ACCOUNT = (re.compile(r'without an account|no account (needed|required)|sem (uma )?conta', re.I),
              re.compile(r'\baccount\b.*\boptional\b|\boptional\b.*\baccount\b|\bconta\b.*\bopcional\b|\bopcional\b.*\bconta\b', re.I))
# docs/ is the website (GitHub Pages); docs/superpowers holds design notes, not pages. The site's 404 page comes from
# .github/pages; store-listing/paste holds the text pasted into Play.
FILES = sorted([*ROOT.glob('docs/*.html'), *ROOT.glob('docs/*.md'), *ROOT.glob('store-listing/**/*.md'),
                *ROOT.glob('store-listing/**/*.html'), *ROOT.glob('store-listing/paste/*.txt'),
                ROOT / '.github/pages/404.html'])
# The pages a person sees, where the old name may not appear.
NAMED_PAGES = {*ROOT.glob('docs/*.html'), ROOT / '.github/pages/404.html'}


def main() -> int:
    hits = []
    for path in FILES:
        for number, line in enumerate(path.read_text(encoding='utf-8').splitlines(), 1):
            for word in FORBIDDEN:
                if word in line:
                    hits.append(f'{path.relative_to(ROOT).as_posix()}:{number}: {word}')
            if path in NAMED_PAGES and OLD_NAME.search(line):
                hits.append(f'{path.relative_to(ROOT).as_posix()}:{number}: MyBooks')
            if any(rule.search(line) for rule in NO_ACCOUNT):
                hits.append(f'{path.relative_to(ROOT).as_posix()}:{number}: account not required')
    for hit in hits:
        print(hit)
    if hits:
        return 1
    print('PUBLIC PAGES OK')
    return 0


if __name__ == '__main__':
    sys.exit(main())
