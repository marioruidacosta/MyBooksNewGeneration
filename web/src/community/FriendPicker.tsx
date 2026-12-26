import type { Person } from './model'
import { Avatar } from './ui'

/** A list of friends with ticks. Past [max], the ones not chosen can't be ticked. */
export function FriendPicker({
  friends, chosen, onToggle, max,
}: { friends: Person[]; chosen: ReadonlySet<string>; onToggle: (id: string) => void; max: number }) {
  return (
    <ul className="suggest-friends">
      {friends.map((p) => (
        <li key={p.id}>
          <label>
            <input
              type="checkbox"
              aria-label={p.displayName}
              checked={chosen.has(p.id)}
              disabled={chosen.size >= max && !chosen.has(p.id)}
              onChange={() => onToggle(p.id)}
            />
            <Avatar person={p} size={32} />
            <span className="suggest-friends__name">{p.displayName}</span>
          </label>
        </li>
      ))}
    </ul>
  )
}
