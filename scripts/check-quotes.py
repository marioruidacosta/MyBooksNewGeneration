"""Checks the book quotes against their sources (run by hand: it needs the network).

For every quote added after the first list (commit d4a3905), scripts/quote-sources.json gives the text's source (a
Project Gutenberg plain text, or a Wikisource page read with action=raw, or action=render for a page made from scans), the year the work (or the translation used)
was first published with a page that says so, and the death years of the author and the translator. A quote passes
when:

- it was first published before 1931 and its author and translator died before 1956;
- its text, normalised (typographic quotes, dashes, whitespace, wiki and Gutenberg markup), is in the source;
- the publication year appears on the page given for it, and the author's death year on the author's Wikipedia page;
- every quote's `wiki` article has a lead image (the portrait the apps show).

Usage: python scripts/check-quotes.py [--offline]   (--offline reads only what is already in scripts/.quote-cache/)
Prints one line per failure and "OK n quotes" when there is none; exits 1 on any failure.
"""

import hashlib
import html
import json
import os
import re
import subprocess
import sys
import unicodedata
import urllib.parse

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
QUOTES_TS = os.path.join(ROOT, 'web', 'src', 'quotes', 'quotes.ts')
SOURCES = os.path.join(ROOT, 'scripts', 'quote-sources.json')
CACHE = os.path.join(ROOT, 'scripts', '.quote-cache')
# The list as it was before this check existed; those lines were checked by hand.
FIRST_LIST = 'd4a3905'
LAST_YEAR = 1930
LAST_DEATH = 1955
AGENT = 'LibravioQuoteCheck/1.0 (book quote checker)'

OFFLINE = '--offline' in sys.argv


def fetch(url):
    """The body of [url], from the cache when it is there."""
    os.makedirs(CACHE, exist_ok=True)
    path = os.path.join(CACHE, hashlib.sha1(url.encode('utf-8')).hexdigest())
    if not os.path.exists(path):
        if OFFLINE:
            raise IOError('not cached: ' + url)
        # Wikipedia answers 429 to many requests in a row: curl waits and tries again.
        done = subprocess.run(
            ['curl', '--ssl-no-revoke', '-sL', '--fail', '--retry', '5', '--retry-delay', '5', '-A', AGENT, '-o', path, url],
            capture_output=True,
        )
        if done.returncode != 0:
            if os.path.exists(path):
                os.remove(path)
            raise IOError('download failed (curl %d): %s' % (done.returncode, url))
    with open(path, 'rb') as f:
        body = f.read().decode('utf-8', errors='replace')
    # A wiki page that only redirects (#REDIRECT [[Title]], in any language): the page it points to.
    redirect = re.match(r'\s*#[^\[\n]*\[\[([^\]|#]+)', body)
    if redirect and 'action=raw' in url:
        site = re.match(r'(https://[^/]+/w/index\.php\?title=)', url).group(1)
        return fetch(site + urllib.parse.quote(redirect.group(1).strip().replace(' ', '_')) + '&action=raw')
    return body


QUOTE_CHARS = {
    '‘': "'", '’': "'", '‚': "'", '‛': "'", '′': "'", '`': "'",
    '“': '"', '”': '"', '„': '"', '‟': '"', '″': '"', '«': '"', '»': '"',
    '–': '-', '—': '-', '―': '-', '‐': '-', '‑': '-', '…': '...', ' ': ' ',
}


def normalise(text):
    s = re.sub(r'<br\s*/?>', ' ', text, flags=re.I)
    # Rendered Wikisource pages (action=render): the text without the HTML.
    s = html.unescape(re.sub(r'<[^>]*>', '', s))
    s = unicodedata.normalize('NFC', s)
    s = re.sub(r'\[\[(?:[^|\]]*\|)?([^\]]*)\]\]', r'\1', s)
    s = s.replace("'''", '').replace("''", '').replace('_', '')
    s = ''.join(QUOTE_CHARS.get(c, c) for c in s)
    s = re.sub(r'-{2,}', '-', s)
    s = re.sub(r'\s*-\s*', ' - ', s)
    return re.sub(r'\s+', ' ', s).strip()


TS_STRING = r"'((?:[^'\\]|\\.)*)'"
TS_ENTRY = re.compile(
    r'\{ text: %s, author: %s, work: %s, lang: %s, wiki: %s \}' % ((TS_STRING,) * 5)
)


def ts_unescape(s):
    return re.sub(r'\\(.)', lambda m: '\n' if m.group(1) == 'n' else m.group(1), s)


def quotes_in(ts):
    return [
        dict(zip(('text', 'author', 'work', 'lang', 'wiki'), map(ts_unescape, m.groups())))
        for m in TS_ENTRY.finditer(ts)
    ]


def wiki_page(wiki):
    lang, title = wiki.split(':', 1)
    return lang, title


def raw_url(lang, title, site='wikipedia'):
    return 'https://%s.%s.org/w/index.php?title=%s&action=raw' % (lang, site, urllib.parse.quote(title))


def self_check():
    """What normalising must make equal, and what it must not."""
    assert normalise('“Hope”—it’s\n  here') == normalise('"Hope"--it\'s here')
    assert normalise("a<br/>''b'' [[X|c]] _d_ <i>e</i>&amp;") == 'a b c d e&'
    assert normalise('Reader, I married her.') not in normalise('Reader, I married him.')


def main():
    self_check()
    failures = []
    with open(QUOTES_TS, encoding='utf-8') as f:
        quotes = quotes_in(f.read())
    first = subprocess.run(
        ['git', '-C', ROOT, 'show', '%s:web/src/quotes/quotes.ts' % FIRST_LIST], capture_output=True, check=True,
    ).stdout.decode('utf-8')
    kept = {q['text'] for q in quotes_in(first)}
    with open(SOURCES, encoding='utf-8') as f:
        sources = {s['text']: s for s in json.load(f)}

    for q in quotes:
        label = '%s (%s)' % (q['text'].split('\n')[0][:50], q['author'])
        # The portrait.
        lang, title = wiki_page(q['wiki'])
        try:
            summary = json.loads(fetch('https://%s.wikipedia.org/api/rest_v1/page/summary/%s' % (lang, urllib.parse.quote(title))))
            if not summary.get('thumbnail', {}).get('source'):
                failures.append('%s: no lead image on %s' % (label, q['wiki']))
        except (IOError, ValueError) as e:
            failures.append('%s: %s' % (label, e))

        if q['text'] in kept:
            continue
        s = sources.get(q['text'])
        if s is None:
            failures.append('%s: no source entry' % label)
            continue
        if s['published'] > LAST_YEAR:
            failures.append('%s: first published %d' % (label, s['published']))
        if s['authorDied'] > LAST_DEATH:
            failures.append('%s: author died %d' % (label, s['authorDied']))
        if s.get('translatorDied') is not None and s['translatorDied'] > LAST_DEATH:
            failures.append('%s: translator died %d' % (label, s['translatorDied']))
        try:
            if normalise(q['text']) not in normalise(fetch(s['source'])):
                failures.append('%s: not found in %s' % (label, s['source']))
        except IOError as e:
            failures.append('%s: %s' % (label, e))
        try:
            if str(s['published']) not in fetch(s['publishedRef']):
                failures.append('%s: %d not on %s' % (label, s['published'], s['publishedRef']))
        except IOError as e:
            failures.append('%s: %s' % (label, e))
        try:
            if str(s['authorDied']) not in fetch(raw_url(lang, title)):
                failures.append('%s: death year %d not on %s' % (label, s['authorDied'], q['wiki']))
        except IOError as e:
            failures.append('%s: %s' % (label, e))
        if s.get('translatorDied') is not None:
            try:
                if str(s['translatorDied']) not in fetch(s['translatorRef']):
                    failures.append('%s: translator death year not on %s' % (label, s['translatorRef']))
            except (IOError, KeyError) as e:
                failures.append('%s: translator: %s' % (label, e))

    unused = set(sources) - {q['text'] for q in quotes}
    for text in sorted(unused):
        failures.append('source entry for a quote not in the list: %s' % text[:50])

    for line in failures:
        print(line)
    if failures:
        print('FAILED %d of %d quotes' % (len({f.split(':')[0] for f in failures}), len(quotes)))
        return 1
    print('OK %d quotes' % len(quotes))
    return 0


if __name__ == '__main__':
    sys.exit(main())
