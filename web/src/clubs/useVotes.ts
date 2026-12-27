import { useRef, useState } from 'react'
import type { ClubsApi } from './api'
import { withVote, type Club } from './model'

type Vote = boolean | null
const voted = (club: Club, votes: ReadonlyMap<number, Vote>): Club => (votes.size === 0 ? club : {
  ...club, suggestions: club.suggestions.map((s) => (votes.has(s.id) ? withVote(s, votes.get(s.id)!) : s)),
})

/**
 * My votes on a club's suggestions. They show at once, over whatever page loads meanwhile. Each book's are sent one after
 * the other, so that the last tap is the vote that counts.
 */
export function useVotes(clubs: ClubsApi, { data, loading, reload, setData }: {
  data: Club | null
  loading: boolean
  reload: () => void
  setData: (update: (club: Club | null) => Club | null) => void
}) {
  /** Those not yet at the server, by the book's id: the ref for the sending, the state for the page. */
  const wanted = useRef(new Map<number, Vote>())
  const [shown, setShown] = useState<ReadonlyMap<number, Vote>>(wanted.current)
  const asking = useRef(loading)
  asking.current = loading

  /** Throws when it can't be sent: then the vote shows as the server has it. */
  const vote = async (book: number, like: Vote) => {
    const sending = wanted.current.has(book)
    wanted.current.set(book, like)
    setShown(new Map(wanted.current))
    if (sending) return
    try {
      let sent: Vote
      do {
        sent = wanted.current.get(book)!
        await clubs.vote(book, sent)
        const there = new Map([[book, sent]])
        setData((c) => c && voted(c, there))
      } while (wanted.current.get(book) !== sent)
    } finally {
      wanted.current.delete(book)
      setShown(new Map(wanted.current))
      // A page asked for before the vote got there would show the club without it.
      if (asking.current) reload()
    }
  }
  return { club: data && voted(data, shown), vote }
}
