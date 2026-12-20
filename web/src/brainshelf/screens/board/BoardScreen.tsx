import type { KeyboardEvent } from 'react'
import type { BoardRow } from '../../api/types'
import { ErrorBanner } from '../../app/ErrorBanner'
import { Avatar } from '../../../community/ui'
import { useOptionalCommunity } from '../../../community/useCommunity'
import { initials } from '../../../shell/account'
import { gapBefore, PLACE_LABELS, PODIUM_SIZES, splitPodium } from './boardLayout'
import { useBoard } from './useBoard'
import type { BoardTab } from './useBoard'

const TABS: Array<[BoardTab, string]> = [['today', 'Today'], ['all_time', 'All time']]

/** The ring colour follows the rank (not the position), so tied players share it. */
const ringFor = (row: BoardRow) => (row.rank >= 1 && row.rank <= 3 ? row.rank : undefined)

function RingedAvatar({ row, size, label }: { row: BoardRow; size: number; label: string }) {
  const ring = ringFor(row)
  return (
    <span className={`rank-ring${ring ? ` rank-ring-${ring}` : ''}`} role="img" aria-label={label}>
      <Avatar person={row} size={size} letters={initials(row.displayName, row.username)} />
    </span>
  )
}

function Podium({ podium }: { podium: BoardRow[] }) {
  return (
    <ul className="podium board-list" aria-label="Podium">
      {podium.map((row, i) => {
        const place = PLACE_LABELS[Math.min(Math.max(row.rank, 1), 3) - 1]
        return (
          <li key={row.userId} className={`podium-place bs-step bs-step--${Math.min(Math.max(row.rank, 1), 3)}${row.isMe ? ' me' : ''}`}>
            <RingedAvatar row={row} size={PODIUM_SIZES[i]} label={row.isMe ? `${place}, you` : place} />
            <span className="podium-name name">@{row.username}</span>
            <strong>{`${row.score} pts`}</strong>
            {row.streak > 0 && <span className="small">{`🔥 ${row.streak}`}</span>}
          </li>
        )
      })}
    </ul>
  )
}

function BoardRowItem({ row }: { row: BoardRow }) {
  return (
    <li className={`board-row bs-rowtile${row.isMe ? ' me' : ''}`}>
      <span className="board-rank">{row.rank}</span>
      <RingedAvatar row={row} size={40} label={`${row.displayName}'s picture`} />
      <span className="board-name">
        <span className="name">@{row.username}</span>
        {row.streak > 0 && <span className="small">{`🔥 ${row.streak}`}</span>}
      </span>
      <strong>{`${row.score} pts`}</strong>
    </li>
  )
}

export function BoardScreen() {
  const board = useBoard()
  const community = useOptionalCommunity()
  const noProfile = community?.status === 'ready' && !community.profile
  const { podium, rest } = splitPodium(board.rows)
  // Left and Right (Home and End) move between the tabs; only the selected tab is in the Tab order.
  const onTabKey = (e: KeyboardEvent<HTMLDivElement>) => {
    const at = TABS.findIndex(([id]) => id === board.tab)
    const to = e.key === 'ArrowRight' ? (at + 1) % TABS.length
      : e.key === 'ArrowLeft' ? (at - 1 + TABS.length) % TABS.length
        : e.key === 'Home' ? 0
          : e.key === 'End' ? TABS.length - 1
            : -1
    if (to < 0) return
    e.preventDefault()
    board.selectTab(TABS[to][0])
    document.getElementById(`board-tab-${TABS[to][0]}`)?.focus()
  }
  return (
    <main className="screen">
      <h1>Board</h1>
      <div role="tablist" aria-label="Board" className="tabs" onKeyDown={onTabKey}>
        {TABS.map(([id, label]) => (
          <button key={id} id={`board-tab-${id}`} type="button" role="tab" className="tab" aria-selected={board.tab === id}
            aria-controls="board-panel" tabIndex={board.tab === id ? 0 : -1} onClick={() => board.selectTab(id)}>
            {label}
          </button>
        ))}
      </div>
      {noProfile && (
        <button type="button" className="link-button strong" onClick={community.nav.openAccount}>
          Make a community profile to appear on the board
        </button>
      )}
      <div id="board-panel" role="tabpanel" aria-labelledby={`board-tab-${board.tab}`} className="tab-panel">
        {board.error && <ErrorBanner error={board.error} onRetry={() => void board.reload()} />}
        {!board.error && board.loading && board.rows.length === 0 && <p role="status" className="center soft">Loading…</p>}
        {!board.error && !board.loading && board.rows.length === 0 && <p>Nobody is on the board yet.</p>}
        {board.rows.length > 0 && (
          <>
            <Podium podium={podium} />
            {rest.length > 0 && (
              <ul className="board-list" aria-label="Ranking">
                {rest.map((row, i) => (
                  <FragmentRow key={row.userId} gap={gapBefore(board.rows, i + 3)} row={row} />
                ))}
              </ul>
            )}
          </>
        )}
      </div>
    </main>
  )
}

function FragmentRow({ gap, row }: { gap: boolean; row: BoardRow }) {
  return (
    <>
      {gap && <li className="board-gap" aria-hidden="true">⋮</li>}
      <BoardRowItem row={row} />
    </>
  )
}
