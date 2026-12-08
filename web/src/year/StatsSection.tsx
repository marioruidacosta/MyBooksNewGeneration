import { useState } from 'react'
import { comparedText, groupedNumber, scoreText, type ReadingStats } from './readingStats'

const MONTH_NAMES = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December']

const booksText = (n: number) => (n === 1 ? '1 book' : `${String(n)} books`)

/** A headline number with a short note under it; the three side by side are always the same height. */
function Tile({ label, value, note, star = false }: { label: string; value: string; note: string; star?: boolean }) {
  return (
    <div className="stat-tile">
      <span className="stat-tile__label">{label}</span>
      <span className="stat-tile__value">
        {value}
        {star && <span className="stat-tile__star" aria-hidden="true">★</span>}
      </span>
      {note !== '' && <span className="stat-tile__note">{note}</span>}
    </div>
  )
}

/**
 * Books per month, as the app draws it: one colour, thin bars with rounded tops on the baseline, the busiest month
 * labelled, and a tap on any bar names its month and count.
 */
function MonthlyBars({ stats }: { stats: ReadingStats }) {
  const [selected, setSelected] = useState<number | null>(null)
  const max = Math.max(1, ...stats.perMonth)
  const busiest = stats.perMonth.indexOf(Math.max(...stats.perMonth))
  return (
    <div className="month-bars">
      <h3>Books per month</h3>
      <p className="month-bars__hint" aria-live="polite">
        {selected === null ? 'Tap a bar for its month' : `${MONTH_NAMES[selected]}: ${booksText(stats.perMonth[selected])}`}
      </p>
      <div className="month-bars__plot">
        {stats.perMonth.map((n, i) => (
          <button
            key={MONTH_NAMES[i]}
            type="button"
            className="month-bars__slot"
            aria-label={`${MONTH_NAMES[i]}: ${booksText(n)}`}
            aria-pressed={selected === i}
            onClick={() => setSelected(i)}
          >
            {n > 0 && (
              <span className="month-bars__bar" style={{ height: `calc((100% - 18px) * ${String(n / max)})` }}>
                {i === busiest && <span className="month-bars__value">{n}</span>}
              </span>
            )}
          </button>
        ))}
      </div>
      <div className="month-bars__months" aria-hidden="true">
        {MONTH_NAMES.map((m, i) => (
          <span key={m} data-selected={i === selected}>{m[0]}</span>
        ))}
      </div>
    </div>
  )
}

/** A ranked list: "1. José Saramago · 2". */
function TopList({ title, names }: { title: string; names: [string, number][] }) {
  return (
    <div className="top-list">
      <h3>{title}</h3>
      {names.length === 0 ? (
        <p>–</p>
      ) : (
        <ol>
          {names.map(([name, count], i) => (
            <li key={name}>{`${String(i + 1)}. ${name} · ${String(count)}`}</li>
          ))}
        </ol>
      )}
    </div>
  )
}

/** A year of reading, as the app's: year chips, headline numbers, books per month, and the top authors and publishers. */
export function StatsSection({ years, stats, onYear }: { years: number[]; stats: ReadingStats; onYear: (year: number) => void }) {
  return (
    <div className="stats">
      <div className="stats__years" role="group" aria-label="Year">
        {years.map((y) => (
          <button key={y} type="button" className="chip" aria-pressed={y === stats.year} onClick={() => onYear(y)}>
            {y}
          </button>
        ))}
      </div>
      {stats.books === 0 ? (
        <p className="stats__none">No books finished in {stats.year}.</p>
      ) : (
        <>
          <div className="stats__tiles">
            <Tile label="Books" value={String(stats.books)} note={comparedText(stats)} />
            <Tile
              label="Pages"
              value={groupedNumber(stats.pages)}
              note={stats.withoutPages > 0 ? `${booksText(stats.withoutPages)} without a page count` : ''}
            />
            <Tile
              label="Average score"
              value={stats.averageScore === null ? '–' : scoreText(stats.averageScore)}
              note={stats.rated > 0 ? `from ${String(stats.rated)} rated` : 'none rated'}
              star={stats.averageScore !== null}
            />
          </div>
          <MonthlyBars key={stats.year} stats={stats} />
          <div className="stats__tops">
            <TopList title="Top authors" names={stats.topAuthors} />
            <TopList title="Top publishers" names={stats.topPublishers} />
          </div>
        </>
      )}
    </div>
  )
}
