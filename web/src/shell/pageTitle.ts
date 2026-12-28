import { APP_NAME } from '../appName'

const PAGES: Record<string, string> = {
  '': 'Library',
  add: 'Add a book',
  scan: 'Scan',
  import: 'Import',
  tidy: 'Tidy up',
  challenges: 'Challenges',
  review: 'Year in review',
  community: 'Community',
  physical: 'Physical library',
  news: 'Book news',
  quotes: 'Quotes',
  notifications: 'Notifications',
  'favourite-authors': 'Favourite authors',
  'favourite-publishers': 'Favourite publishers',
  releases: 'New books in Portugal',
  brainshelf: 'Brainshelf',
  invite: 'Invitation',
}
const COMMUNITY_PAGES: Record<string, string> = { clubs: 'Book clubs', club: 'Book club' }

/** The browser tab's title for [pathname]: "Stoner · Libravio" on a book's page ([titleOf] gives a book's title). */
export function pageTitle(pathname: string, titleOf: (bookId: string) => string | undefined): string {
  const [, page = '', id = ''] = pathname.split('/')
  const name = page === 'book' ? titleOf(id) : (page === 'community' && COMMUNITY_PAGES[id]) || PAGES[page]
  return name ? `${name} · ${APP_NAME}` : APP_NAME
}
