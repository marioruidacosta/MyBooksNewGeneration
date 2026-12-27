import { Icon } from './ClubUi'
import type { ClubSuggestion } from './model'

/** What members think of a suggested book: the totals, never who. */
export function Totals({ suggestion: { likes, dislikes } }: { suggestion: ClubSuggestion }) {
  return (
    <p className="club-totals">
      <span><Icon name="like" />Like <b>{likes}</b></span>
      <span><Icon name="dislike" />Don't like <b>{dislikes}</b></span>
    </p>
  )
}

/** My vote on a suggested book, beside the totals. A tap on the one given takes it back. */
export function VoteButtons({ suggestion: { book, likes, dislikes, myVote }, onVote }: { suggestion: ClubSuggestion; onVote: (like: boolean | null) => void }) {
  const button = (like: boolean, label: string, count: number) => (
    <button type="button" aria-pressed={myVote === like} aria-label={`${label} ${book.title}: ${count}`} onClick={() => onVote(myVote === like ? null : like)}>
      <Icon name={like ? 'like' : 'dislike'} />{label} <b>{count}</b>
    </button>
  )
  return <div className="club-votes">{button(true, 'Like', likes)}{button(false, "Don't like", dislikes)}</div>
}
