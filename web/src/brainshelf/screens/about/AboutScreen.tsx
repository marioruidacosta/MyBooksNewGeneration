import type { CSSProperties } from 'react'
import { KindIcon } from '../../app/kinds'
import { KIND_STYLE } from '../../app/kindStyle'
import type { Kind } from '../../core/kinds'

const HOW_TO_PLAY: Array<[Kind, string]> = [
  ['secret_rule', 'A hidden rule decides which words or numbers fit. Test items to see if they fit, then say which of the check items fit.'],
  ['glyph', 'Invented symbols stand for words. Study the examples, work out the dictionary, then translate the target by tapping words.'],
  ['bridge', 'Connect the start word to the target word with a chain of related words, at most 4 links. Rejected links cost nothing.'],
  ['first_line', 'Name the book from its opening line. Clues unlock as you miss: the initials, the decade, the country. You have 6 guesses.'],
  ['shelf_order', 'Put five books in the order they were first published. You have 4 tries, and each try shows which books sit in the right place.'],
  ['books_quiz', 'Five questions about books: authors, characters, settings, awards and more. Each question gives you 20 seconds, timed by the server, so a reload does not reset it. 50:50 removes two wrong answers and halves that question\'s points.'],
]

const CREDITS = [
  'ConceptNet 5.7, by Speer, Chin and Havasi, licensed CC BY-SA 4.0 (conceptnet.io).',
  'wordfreq, by Robyn Speer, data licensed CC BY-SA 4.0.',
  'Book titles, authors, publication years and quiz facts: Wikidata (CC0).',
  'Opening lines of public-domain books, checked against Project Gutenberg texts.',
]

/** How to play and the credits. */
export function AboutScreen() {
  return (
    <main className="screen about">
      <h1>About</h1>
      <h2>How to play</h2>
      {HOW_TO_PLAY.map(([kind, body]) => (
        <section key={kind} className="bs-panel bs-about" style={{ '--c': KIND_STYLE[kind].accent } as CSSProperties}>
          <h3>
            <span className="bs-badge__icon" aria-hidden="true"><KindIcon kind={kind} size={18} /></span>
            {KIND_STYLE[kind].title}
          </h3>
          <p>{body}</p>
        </section>
      ))}
      <p>New puzzles appear every day at 00:00 UTC. The server checks every answer and scores it.</p>
      <h2>Credits</h2>
      <div className="bs-panel bs-credits">
        {CREDITS.map((line) => (
          <p key={line}>{line}</p>
        ))}
      </div>
    </main>
  )
}
