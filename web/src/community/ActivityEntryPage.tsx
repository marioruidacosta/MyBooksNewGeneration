import { useEffect, useState } from 'react'
import { FeedList } from './FeedCard'
import type { FeedEntry } from './model'
import { NeedsProfile } from './CommunityPage'
import { PersonRow } from './ui'
import { useCommunity } from './useCommunity'
import { useLoaded } from './useLoaded'

/** Where a like notification opens: the activity, as in the feed, with who liked it below. */
function ActivityEntry({ id }: { id: number }) {
  const { api } = useCommunity()
  const { data, error, loading } = useLoaded(async () => {
    const entry = await api.activityEntry(id)
    return { entry, likers: entry ? await api.likers(id) : [] }
  }, `activity:${String(id)}`)
  const [entry, setEntry] = useState<FeedEntry | null>(null)
  useEffect(() => setEntry(data?.entry ?? null), [data])

  return (
    <main className="community-page activity-page">
      <h1>Activity</h1>
      {loading && <p className="loading-inline">Loading…</p>}
      {error && <p className="error" role="alert">{error}</p>}
      {!loading && !error && !entry && <p className="empty">This activity is no longer available.</p>}
      {entry && (
        <>
          <FeedList items={[{ type: 'single', key: `e:${String(entry.id)}`, entry }]} onChange={setEntry} />
          <h2 id="activity-likers">Liked by</h2>
          <ul className="person-list" aria-labelledby="activity-likers">
            {data?.likers.map((p) => <PersonRow key={p.id} person={p} />)}
          </ul>
        </>
      )}
    </main>
  )
}

export function ActivityEntryPage({ id }: { id: number }) {
  return <NeedsProfile><ActivityEntry id={id} /></NeedsProfile>
}
