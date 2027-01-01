import { useEbookPruning } from './ebooks/ebookFiles'
import { shelfFor } from './ebooks/shelf'
import { isInstalled } from './pwa/installed'
import { Suspense, lazy, useCallback, useContext, useEffect, useMemo, useState, useSyncExternalStore, type ReactNode } from 'react'
import { findShelf } from './physical/model'
import { photoCopies } from './share/photoCopies'
import {
  Link,
  Navigate,
  Outlet,
  RouterProvider,
  createRootRouteWithContext,
  createRoute,
  createRouter,
  redirect,
  useNavigate,
  useRouter,
  useLocation,
} from '@tanstack/react-router'
import { SignIn, type SignInInvitation } from './auth/SignIn'
import { signOut } from './auth/signOut'
import { useSession } from './auth/useSession'
import { AccountEmailContext } from './shell/account'
import { MeButton } from './shell/MeButton'
import { pageTitle } from './shell/pageTitle'
import { AddPage } from './add/AddPage'
import { ManualAdd } from './add/ManualAdd'
import { BookPage } from './book/BookPage'
import { EditBookPage } from './book/EditBookPage'
import { CoverContext } from './covers/storage'
import { JumpBox } from './jump/JumpBox'
import { SearchContext } from './jump/searchContext'
import { LibraryPage } from './library/LibraryPage'
import { PageBoundary } from './PageBoundary'
import { UpdateNotice } from './pwa/UpdateNotice'
import { updates } from './pwa/updates'
import { Publisher } from './share/publisher'
import { SharingContext } from './share/SharingContext'
import { supabase } from './supabase'
import { createSupabaseSyncApi, type SyncApi } from './sync/api'
import { SaveBadge } from './sync/SaveBadge'
import { LibraryStore } from './sync/store'
import { StoreContext, useOptionalStore, useStore } from './sync/StoreContext'
import type { LibraryStore as Store } from './sync/store'
import { useLibraryStore, useWarnBeforeClosing } from './sync/useLibraryStore'
import { ToastProvider } from './ui/Toast'
import { usePhone } from './ui/usePhone'
import { TopMore } from './shell/TopMore'
import { useCommitOnHide } from './ui/useCommitOnHide'
import { BottomBar } from './shell/BottomBar'
import { createClubsApi } from './clubs/api'
import { createCommunityApi, invitedBy } from './community/api'
import { CommunityProvider } from './community/CommunityProvider'
import { shelfIds } from './physical/model'
import { bookcasesOf } from './physical/places'
import { FollowSuggestions, SuggestionBadge } from './community/SuggestionBadge'
import { CommunityContext, useOptionalCommunity, type CommunityNav } from './community/useCommunity'
import { Bell } from './notifications/Bell'
import { NoticesProvider } from './notifications/NoticesContext'
import { NotificationsPage } from './notifications/NotificationsPage'
import { gatherInputs } from './notifications/noticeCenter'
import type { NoticeTarget } from './notifications/notices'
import { releasesClient } from './releases/releasesClient'
import type { ChallengeFocus } from './year/activityCards'
import { InstallHint } from './pwa/InstallHint'
import { brainshelfPages, lazyScreens } from './brainshelf/routes'
import { APP_NAME } from './appName'
import { currentOccasion } from './brand/occasion'
import { OwlPicture } from './brand/OwlPicture'
import { keepCoversOf } from './covers/keepCovers'

// The import and tidy pages (with the ZIP reader and the import code) load when first opened.
const ImportPage = lazy(() => import('./io/ImportPage').then((m) => ({ default: m.ImportPage })))
const TidyPage = lazy(() => import('./tidy/TidyPage').then((m) => ({ default: m.TidyPage })))
// The scanner and its readers load only when it opens.
const ScanPage = lazy(() => import('./scan/ScanPage').then((m) => ({ default: m.ScanPage })))
const ReaderPage = lazy(() => import('./ebooks/ReaderPage').then((m) => ({ default: m.ReaderPage })))
const FavouritePublishersPage = lazy(() => import('./notifications/FavouritePublishersPage').then((m) => ({ default: m.FavouritePublishersPage })))
const FavouriteAuthorsPage = lazy(() => import('./notifications/FavouriteAuthorsPage').then((m) => ({ default: m.FavouriteAuthorsPage })))
const QuotesPage = lazy(() => import('./quotes/QuotesPage').then((m) => ({ default: m.QuotesPage })))
const ReleasesPage = lazy(() => import('./releases/ReleasesPage').then((m) => ({ default: m.ReleasesPage })))
const NewsPage = lazy(() => import('./news/NewsPage').then((m) => ({ default: m.NewsPage })))
const ChallengesPage = lazy(() => import('./year/ChallengesPage').then((m) => ({ default: m.ChallengesPage })))
const YearReviewPage = lazy(() => import('./year/YearReviewPage').then((m) => ({ default: m.YearReviewPage })))
const ActivityEntryPage = lazy(() => import('./community/ActivityEntryPage').then((m) => ({ default: m.ActivityEntryPage })))
const ClubsPage = lazy(() => import('./clubs/ClubsPage').then((m) => ({ default: m.ClubsPage })))
const ClubPage = lazy(() => import('./clubs/ClubPage').then((m) => ({ default: m.ClubPage })))
const CommunityPage = lazy(() => import('./community/CommunityPage').then((m) => ({ default: m.CommunityPage })))
const InviteDialog = lazy(() => import('./community/InviteDialog').then((m) => ({ default: m.InviteDialog })))
const PeoplePage = lazy(() => import('./community/PeoplePage').then((m) => ({ default: m.PeoplePage })))
const PersonPage = lazy(() => import('./community/PersonPage').then((m) => ({ default: m.PersonPage })))
const AccountPage = lazy(() => import('./community/AccountPage').then((m) => ({ default: m.AccountPage })))
const PhysicalLibraryPage = lazy(() => import('./physical/PhysicalLibraryPage').then((m) => ({ default: m.PhysicalLibraryPage })))
const BookcaseEditPage = lazy(() => import('./physical/BookcaseEditPage').then((m) => ({ default: m.BookcaseEditPage })))
const BookcasePage = lazy(() => import('./physical/BookcasePage').then((m) => ({ default: m.BookcasePage })))
const ShelfPage = lazy(() => import('./physical/ShelfPage').then((m) => ({ default: m.ShelfPage })))
const WithoutPlacePage = lazy(() => import('./physical/WithoutPlacePage').then((m) => ({ default: m.WithoutPlacePage })))

const loadingPage = <p className="loading">Loading…</p>

interface RouterContext {
  signedIn: boolean
}

/** How many pages back the library is, when the page shown was opened from it; the library itself is 0. */
const useStepsToLibrary = () => useLocation({ select: (l) => (l.pathname === '/' ? 0 : l.state.stepsToLibrary) })

/** What the next page opened keeps of it: one page further from the library. */
const oneFurther = (steps: number | undefined) => (steps === undefined ? {} : { state: { stepsToLibrary: steps + 1 } })

/** The search of any signed-in page (Ctrl K): a book of yours to open, or another to add. */
function Jump({ store, compact, search, onSearch }: { store: Store; compact: boolean; search: string | null; onSearch: (query: string | null) => void }) {
  const navigate = useNavigate()
  const steps = useStepsToLibrary()
  const pathname = useLocation({ select: (l) => l.pathname })
  return (
    <JumpBox
      store={store}
      compact={compact}
      search={search}
      onSearch={onSearch}
      onOpen={(id) => {
        // The book already shown: nothing to open, and the browser's Back has no second visit to it to go through.
        if (pathname !== `/book/${id}`) void navigate({ to: '/book/$id', params: { id }, ...oneFurther(steps) })
      }}
      onOpenShelf={(shelfId) => void navigate({ to: '/physical/shelf/$shelfId', params: { shelfId } })}
      onSetGoal={() => void navigate({ to: '/challenges' })}
      onAddYourself={(isbn) => void navigate({ to: '/add/manual', search: isbn === null ? {} : { isbn } })}
    />
  )
}

/** The notifications, made from the library, the community (when joined) and New in Portugal; for the bell and its page. */
function NoticesRoot({ store, children }: { store: Store | null; children: ReactNode }) {
  return store ? <NoticesFor store={store}>{children}</NoticesFor> : <>{children}</>
}

function NoticesFor({ store, children }: { store: Store; children: ReactNode }) {
  const community = useContext(CommunityContext)
  const api = community?.api ?? null
  const clubs = community?.clubs ?? null
  const owner = useContext(CoverContext)?.owner ?? null
  const source = useCallback((now: number) => gatherInputs(store, api, owner, releasesClient(), now, clubs), [store, api, owner, clubs])
  return <NoticesProvider source={source}>{children}</NoticesProvider>
}

/** Each row opens its page on top of this one, so back comes here. */
function NotificationsRoute() {
  const store = useStore()
  const navigate = useNavigate()
  const open = (t: NoticeTarget) => {
    switch (t.to) {
      case 'year-review': return void navigate({ to: '/review', search: { year: t.year } })
      case 'suggestions':
      case 'feed': return void navigate({ to: '/community' })
      case 'activity': return void navigate({ to: '/community/activity/$id', params: { id: String(t.id) } })
      case 'friends-day': return void navigate({ to: '/community', search: { entry: t.entryId } })
      case 'people': return void navigate({ to: '/community/people' })
      case 'person': return void navigate({ to: '/community/person/$id', params: { id: t.id } })
      case 'book': return void navigate({ to: '/book/$id', params: { id: t.id } })
      case 'release': return void navigate({ to: '/releases', search: { month: t.month, book: t.id } })
      case 'releases': return void navigate({ to: '/releases' })
      case 'clubs': return void navigate({ to: '/community/clubs' })
      case 'club': return void navigate({ to: '/community/club/$id', params: { id: String(t.id) } })
    }
  }
  return (
    <PageBoundary>
      <NotificationsPage
        store={store}
        onOpen={open}
        onFavouriteAuthors={() => void navigate({ to: '/favourite-authors' })}
        onFavouritePublishers={() => void navigate({ to: '/favourite-publishers' })}
      />
    </PageBoundary>
  )
}

function NoticesBell() {
  const navigate = useNavigate()
  return <Bell onOpenList={() => void navigate({ to: '/notifications' })} />
}

/** The community for the signed-in account's pages; its profile is loaded when a page first needs it. */
function WithCommunity({ children }: { children: ReactNode }) {
  const owner = useContext(CoverContext)?.owner
  const navigate = useNavigate()
  const router = useRouter()
  const api = useMemo(() => (owner ? createCommunityApi(supabase, owner) : null), [owner])
  const clubs = useMemo(() => createClubsApi(supabase), [])
  const nav = useMemo<CommunityNav>(() => ({
    personHref: (id) => `${import.meta.env.BASE_URL}community/person/${id}`,
    openPerson: (id) => void navigate({ to: '/community/person/$id', params: { id } }),
    openBook: (id, from) => void navigate({ to: '/book/$id', params: { id }, search: { from } }),
    openPeople: () => void navigate({ to: '/community/people' }),
    openAccount: () => void navigate({ to: '/community/account' }),
    openFeed: () => void navigate({ to: '/community' }),
    openClubs: () => void navigate({ to: '/community/clubs' }),
    openClub: (id) => void navigate({ to: '/community/club/$id', params: { id: String(id) } }),
    openBrainshelf: () => void navigate({ to: '/brainshelf' }),
    back: () => (router.history.canGoBack() ? router.history.back() : void navigate({ to: '/' })),
  }), [navigate, router])
  return api ? <CommunityProvider key={owner} api={api} clubs={clubs} nav={nav}>{children}</CommunityProvider> : <>{children}</>
}

/** The browser tab says which page it is: "Stoner · Libravio". */
function usePageTitle(store: Store | null) {
  const pathname = useLocation({ select: (l) => l.pathname })
  const read = () => pageTitle(pathname, (id) => store?.book(id)?.title)
  const title = useSyncExternalStore(store?.subscribe ?? never, read)
  useEffect(() => {
    document.title = title
  }, [title])
}
const never = () => () => {}

function Shell() {
  const store = useOptionalStore()
  usePageTitle(store)
  const phone = usePhone()
  useCommitOnHide()
  // In the installed app, the ebooks of books gone (here or on another device) go too.
  useEbookPruning(store, store && isInstalled() ? shelfFor(store.owner) : null)
  const publisher = useContext(SharingContext)
  /** The search's words while it is open, or null. */
  const [search, setSearch] = useState<string | null>(null)
  const openSearch = useCallback((query = '') => setSearch(query), [])
  return (
    <SearchContext.Provider value={openSearch}>
    <WithCommunity>
    <FollowSuggestions />
    <ToastProvider pinned={<UpdateNotice watcher={updates} store={store} publisher={publisher} />}>
    <NoticesRoot store={store}>
      {store && (
        <header className={phone ? 'app-bar' : 'app-bar app-bar--wide'}>
          <div className="brand">
            <OwlPicture kind="face" occasion={currentOccasion()} size={32} />
            <span className="wordmark">{APP_NAME}</span>
          </div>
          {!phone && (
            // The phone's four pages, in its order; the rest sit under More so the bar stays one row.
            <nav aria-label="Pages">
              <Link to="/" activeOptions={{ exact: true }}>
                Library
              </Link>
              <Link to="/add">Add a book</Link>
              <Link to="/releases">New books</Link>
              <Link to="/community">Community<SuggestionBadge /></Link>
              <TopMore />
            </nav>
          )}
          <div className="app-bar__tools">
            {/* First, so the empty "all saved" status leaves the search, the bell and the picture side by side. */}
            <SaveBadge store={store} />
            <Jump store={store} compact={phone} search={search} onSearch={setSearch} />
            <NoticesBell />
            <MeButton onSignOut={() => void signOut()} wide={!phone} />
          </div>
        </header>
      )}
      {store && <InstallHint />}
      <Outlet />
      {store && phone && <BottomBar onSignOut={() => void signOut()} />}
    </NoticesRoot>
    </ToastProvider>
    </WithCommunity>
    </SearchContext.Provider>
  )
}

function LibraryRoute() {
  const store = useStore()
  const navigate = useNavigate()
  const onAdd = useCallback(() => void navigate({ to: '/add' }), [navigate])
  const onOpen = useCallback((id: string) => void navigate({ to: '/book/$id', params: { id }, ...oneFurther(0) }), [navigate])
  const onOpenChallenges = useCallback((focus?: ChallengeFocus) => void navigate({ to: '/challenges', search: focus ?? {} }), [navigate])
  return (
    <LibraryPage
      store={store} onAdd={onAdd} onOpen={onOpen} onOpenChallenges={onOpenChallenges} quote={!isInstalled()}
      onScan={() => void navigate({ to: '/scan' })} onImport={() => void navigate({ to: '/import' })}
    />
  )
}

function AddRoute() {
  const store = useStore()
  const navigate = useNavigate()
  const { isbn } = addRoute.useSearch()
  // An older link with an ISBN goes to Enter ISBN manually, which looks it up.
  if (isbn !== undefined) return <Navigate to="/add/manual" search={{ isbn }} replace />
  return (
    <AddPage
      store={store}
      onManual={() => void navigate({ to: '/add/manual', search: {} })}
      onOpen={(id) => void navigate({ to: '/book/$id', params: { id } })}
      onScan={() => void navigate({ to: '/scan' })}
      onRead={(id) => void navigate({ to: '/book/$id/read', params: { id } })}
    />
  )
}

function ManualAddRoute() {
  const store = useStore()
  const navigate = useNavigate()
  const router = useRouter()
  const { isbn, series, seriesNumber = '', authors = '' } = manualAddRoute.useSearch()
  return (
    <ManualAdd
      key={isbn ?? series ?? ''}
      store={store}
      initialIsbn={isbn}
      initial={series === undefined ? undefined : { series, seriesNumber, authors }}
      // From a book's page (its series), back there.
      onBack={() => (series !== undefined && router.history.canGoBack() ? router.history.back() : void navigate({ to: '/add' }))}
      onAdded={(id) => void navigate({ to: '/book/$id', params: { id } })}
    />
  )
}

function ScanRoute() {
  const store = useStore()
  const navigate = useNavigate()
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>
        <ScanPage
          store={store}
          onOpenBook={(id) => void navigate({ to: '/book/$id', params: { id } })}
          onDone={() => void navigate({ to: '/' })}
        />
      </Suspense>
    </PageBoundary>
  )
}

function ShelfScanRoute() {
  const store = useStore()
  const navigate = useNavigate()
  const { shelfId } = shelfScanRoute.useParams()
  const place = findShelf(bookcasesOf(store), shelfId)
  const back = () => void navigate({ to: '/physical/shelf/$shelfId', params: { shelfId } })
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>
        <ScanPage
          key={shelfId}
          store={store}
          shelfId={shelfId}
          title={place ? `Shelf ${place.label}` : undefined}
          onOpenBook={(id) => void navigate({ to: '/book/$id', params: { id }, search: { from: `shelf:${shelfId}` } })}
          onDone={back}
        />
      </Suspense>
    </PageBoundary>
  )
}

function ImportRoute() {
  const store = useStore()
  const covers = useContext(CoverContext)
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>
        <ImportPage store={store} owner={covers?.owner} storage={covers?.storage} />
      </Suspense>
    </PageBoundary>
  )
}

function TidyRoute() {
  const store = useStore()
  const covers = useContext(CoverContext)
  const navigate = useNavigate()
  if (!covers) throw new Error('TidyRoute: no signed-in account')
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>
        <TidyPage
          store={store}
          owner={covers.owner}
          storage={supabase.storage}
          onOpenBook={(id) => void navigate({ to: '/book/$id', params: { id }, search: { from: 'tidy' } })}
        />
      </Suspense>
    </PageBoundary>
  )
}

function ChallengesRoute() {
  const store = useStore()
  const navigate = useNavigate()
  const search = challengesRoute.useSearch()
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>
        <ChallengesPage
          // A new focus is a new page (its dialogs closed).
          key={JSON.stringify(search)}
          store={store}
          focus={'challenge' in search || 'year' in search ? (search as ChallengeFocus) : undefined}
          onOpen={(id) => void navigate({ to: '/book/$id', params: { id } })}
          onOpenChallenge={(focus) => void navigate({ to: '/challenges', search: focus })}
          onOpenReview={(year) => void navigate({ to: '/review', search: { year } })}
        />
      </Suspense>
    </PageBoundary>
  )
}

function YearReviewRoute() {
  const store = useStore()
  const navigate = useNavigate()
  const { year } = yearReviewRoute.useSearch()
  // Publishing needs a community profile (the person's activity is what friends see).
  const community = useOptionalCommunity()
  const api = community?.profile ? community.api : null
  // A book's photo goes as its public copy (made on publishing if missing), so friends see it.
  const publisher = useContext(SharingContext)
  const photoCopy = publisher ? (id: string) => publisher.reviewPhotoCopy(id) : undefined
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>
        <YearReviewPage
          store={store}
          year={year}
          onOpen={(id) => void navigate({ to: '/book/$id', params: { id } })}
          publish={api ? (card) => api.publishYearReview(card) : undefined}
          photoCopy={photoCopy}
        />
      </Suspense>
    </PageBoundary>
  )
}

/** A community page, loaded when first opened. */
function CommunityRoutePage({ children }: { children: ReactNode }) {
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>{children}</Suspense>
    </PageBoundary>
  )
}

function CommunityFeedRoute() {
  const { entry } = communityRoute.useSearch()
  const navigate = useNavigate()
  // Shown once: back to the plain feed, so a later visit starts at the top.
  const onFocused = useCallback(() => void navigate({ to: '/community', search: {}, replace: true, resetScroll: false }), [navigate])
  return <CommunityRoutePage><CommunityPage focusEntry={entry ?? null} onFocused={onFocused} /></CommunityRoutePage>
}

function ActivityEntryRoute() {
  const { id } = activityEntryRoute.useParams()
  return <CommunityRoutePage><ActivityEntryPage id={Number(id)} /></CommunityRoutePage>
}

/** Someone's invitation link: a guest signs in first (the address stays), then is asked over their library. */
function InviteRoute() {
  const { code } = inviteRoute.useParams()
  const signedIn = useOptionalStore() !== null
  const navigate = useNavigate()
  // Choosing a name takes the whole page.
  const [joining, setJoining] = useState(false)
  if (!signedIn) return <InvitedSignIn key={code} code={code} />
  return (
    <>
      {!joining && <LibraryRoute />}
      <PageBoundary>
        <Suspense fallback={null}>
          <InviteDialog key={code} code={code} onJoining={setJoining} onClose={() => void navigate({ to: '/', replace: true })} />
        </Suspense>
      </PageBoundary>
    </>
  )
}

function InvitedSignIn({ code }: { code: string }) {
  const [invitation, setInvitation] = useState<SignInInvitation | null>(null)
  useEffect(() => {
    let live = true
    invitedBy(supabase, code).then(
      (from) => live && setInvitation(from ? { from: from.displayName } : 'ended'),
      () => live && setInvitation({ from: null }),
    )
    return () => {
      live = false
    }
  }, [code])
  return invitation === null ? loadingPage : <SignIn invitation={invitation} />
}

function ClubRoute() {
  const { id } = clubRoute.useParams()
  return <CommunityRoutePage><ClubPage key={id} id={Number(id)} /></CommunityRoutePage>
}

function PersonRoute() {
  const { id } = personRoute.useParams()
  return <CommunityRoutePage><PersonPage id={id} /></CommunityRoutePage>
}

function ReleasesRoute() {
  const store = useStore()
  const navigate = useNavigate()
  const { month, book } = releasesRoute.useSearch()
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>
        <ReleasesPage
          store={store}
          onOpen={(id) => void navigate({ to: '/book/$id', params: { id } })}
          show={month !== undefined && book !== undefined ? { month, id: book } : undefined}
        />
      </Suspense>
    </PageBoundary>
  )
}

function FavouriteAuthorsRoute() {
  const store = useStore()
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>
        <FavouriteAuthorsPage store={store} />
      </Suspense>
    </PageBoundary>
  )
}

function FavouritePublishersRoute() {
  const store = useStore()
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>
        <FavouritePublishersPage store={store} />
      </Suspense>
    </PageBoundary>
  )
}

/** The Quotes page's search, kept while this tab is open. */
let quotesQuery = ''

function QuotesRoute() {
  const store = useStore()
  const navigate = useNavigate()
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>
        <QuotesPage
          store={store}
          onOpen={(id) => void navigate({ to: '/book/$id', params: { id }, search: { from: 'quotes' } })}
          initialQuery={quotesQuery}
          onQuery={(q) => {
            quotesQuery = q
          }}
        />
      </Suspense>
    </PageBoundary>
  )
}

function NewsRoute() {
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>
        <NewsPage />
      </Suspense>
    </PageBoundary>
  )
}

function BookRoute() {
  const store = useStore()
  const { id } = bookRoute.useParams()
  const owner = useContext(CoverContext)?.owner
  if (!owner) throw new Error('BookRoute: no signed-in account')
  const navigate = useNavigate()
  const router = useRouter()
  const steps = useStepsToLibrary()
  const { from } = bookRoute.useSearch()
  const shelfId = from?.startsWith('shelf:') ? from.slice('shelf:'.length) : null
  const clubId = from?.startsWith('club:') ? from.slice('club:'.length) : null
  const back = shelfId !== null
    ? { label: 'Back to the shelf', go: () => void navigate({ to: '/physical/shelf/$shelfId', params: { shelfId } }) }
    : from === 'unplaced'
      ? { label: 'Back to Without a place', go: () => void navigate({ to: '/physical/unplaced' }) }
      : from === 'physical'
        ? { label: 'Back to Physical library', go: () => void navigate({ to: '/physical' }) }
        : from === 'tidy'
          ? { label: 'Back to Tidy up', go: () => void navigate({ to: '/tidy' }) }
          : from === 'quotes'
            ? { label: 'Back to Quotes', go: () => void navigate({ to: '/quotes' }) }
            : clubId !== null
              ? { label: 'Back to the club', go: () => void navigate({ to: '/community/club/$id', params: { id: clubId } }) }
              : from === 'community'
                ? { label: 'Back to the community', go: () => void navigate({ to: '/community' }) }
                : {
                    label: 'Back to the library',
                    // Opened from there: back to that visit, as far down the list as it was left. Else the library anew.
                    go: () => (steps ? router.history.go(-steps) : void navigate({ to: '/' })),
                  }
  return (
    <BookPage
      store={store}
      owner={owner}
      id={id}
      onBack={back.go}
      backLabel={back.label}
      onEdit={() => void navigate({ to: '/book/$id/edit', params: { id }, search: from ? { from } : {} })}
      onOpenShelf={(shelfId) => void navigate({ to: '/physical/shelf/$shelfId', params: { shelfId } })}
      onAddBookcase={() => void navigate({ to: '/physical/new' })}
      onOpenBook={(other) => void navigate({ to: '/book/$id', params: { id: other }, search: from ? { from } : {}, ...oneFurther(steps) })}
      onAddToSeries={(start) => void navigate({ to: '/add/manual', search: start })}
      onRead={() => void navigate({ to: '/book/$id/read', params: { id }, ...oneFurther(steps) })}
      onSetGoal={() => void navigate({ to: '/challenges' })}
    />
  )
}

/** Changing a book's details; Save and Cancel go back to the book, which still knows where it was opened from. */
function EditBookRoute() {
  const store = useStore()
  const { id } = editBookRoute.useParams()
  const { from } = editBookRoute.useSearch()
  const owner = useContext(CoverContext)?.owner
  if (!owner) throw new Error('EditBookRoute: no signed-in account')
  const navigate = useNavigate()
  const router = useRouter()
  return (
    <EditBookPage
      store={store}
      owner={owner}
      id={id}
      onClose={() => {
        // Back, so that the browser's Back from the book doesn't open the form again.
        if (router.history.canGoBack()) router.history.back()
        else void navigate({ to: '/book/$id', params: { id }, search: from ? { from } : {}, replace: true })
      }}
    />
  )
}

/** A book's ebook, read on this device (the installed app). */
function ReaderRoute() {
  const store = useStore()
  const { id } = readerRoute.useParams()
  const navigate = useNavigate()
  const steps = useStepsToLibrary()
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>
        <ReaderPage store={store} bookId={id} shelf={shelfFor(store.owner)} onClose={() => void navigate({ to: '/book/$id', params: { id }, ...oneFurther(steps) })} />
      </Suspense>
    </PageBoundary>
  )
}

function PhysicalRoute() {
  const store = useStore()
  const navigate = useNavigate()
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>
        <PhysicalLibraryPage
          store={store}
          onOpenBook={(id) => void navigate({ to: '/book/$id', params: { id }, search: { from: 'physical' } })}
          onOpenBookcase={(id) => void navigate({ to: '/physical/$id', params: { id } })}
          onAdd={() => void navigate({ to: '/physical/new' })}
          onOpenUnplaced={() => void navigate({ to: '/physical/unplaced' })}
        />
      </Suspense>
    </PageBoundary>
  )
}

function BookcaseEditRoute({ id }: { id: string | null }) {
  const store = useStore()
  const navigate = useNavigate()
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>
        <BookcaseEditPage
          key={id ?? 'new'}
          store={store}
          id={id}
          onDone={() => void (id === null ? navigate({ to: '/physical' }) : navigate({ to: '/physical/$id', params: { id }, replace: true }))}
        />
      </Suspense>
    </PageBoundary>
  )
}

function BookcaseRoute() {
  const store = useStore()
  const navigate = useNavigate()
  const { id } = bookcaseRoute.useParams()
  const back = useCallback(() => void navigate({ to: '/physical' }), [navigate])
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>
        <BookcasePage
          store={store}
          id={id}
          onBack={back}
          onEdit={() => void navigate({ to: '/physical/$id/edit', params: { id } })}
          onOpenShelf={(shelfId) => void navigate({ to: '/physical/shelf/$shelfId', params: { shelfId } })}
        />
      </Suspense>
    </PageBoundary>
  )
}

function ShelfRoute() {
  const store = useStore()
  const navigate = useNavigate()
  const { shelfId } = shelfRoute.useParams()
  const back = useCallback(() => {
    const owner = bookcasesOf(store).find((b) => shelfIds(b).includes(shelfId))
    void (owner ? navigate({ to: '/physical/$id', params: { id: owner.id } }) : navigate({ to: '/physical' }))
  }, [navigate, store, shelfId])
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>
        <ShelfPage
          key={shelfId}
          store={store}
          shelfId={shelfId}
          onBack={back}
          onOpenBook={(id) => void navigate({ to: '/book/$id', params: { id }, search: { from: `shelf:${shelfId}` } })}
          onScan={() => void navigate({ to: '/physical/shelf/$shelfId/scan', params: { shelfId } })}
        />
      </Suspense>
    </PageBoundary>
  )
}

function WithoutPlaceRoute() {
  const store = useStore()
  const navigate = useNavigate()
  return (
    <PageBoundary>
      <Suspense fallback={loadingPage}>
        <WithoutPlacePage
          store={store}
          onBack={() => void navigate({ to: '/physical' })}
          onOpenBook={(id) => void navigate({ to: '/book/$id', params: { id }, search: { from: 'unplaced' } })}
        />
      </Suspense>
    </PageBoundary>
  )
}

const rootRoute = createRootRouteWithContext<RouterContext>()({ component: Shell })

const requireSession = ({ context }: { context: RouterContext }) => {
  if (!context.signedIn) throw redirect({ to: '/sign-in' })
}

const signInRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/sign-in',
  beforeLoad: ({ context }) => {
    if (context.signedIn) throw redirect({ to: '/' })
  },
  component: SignIn,
})
const libraryRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/',
  beforeLoad: requireSession,
  component: LibraryRoute,
})
/** Where a book's Back returns to. Only these kinds, so a link can't make it go anywhere else. */
function bookSearch(search: Record<string, unknown>): { from?: string } {
  const { from } = search
  return typeof from === 'string' && (from === 'physical' || from === 'unplaced' || from === 'tidy' || from === 'quotes' || from === 'community' || /^shelf:[A-Za-z0-9_-]{1,40}$/.test(from) || /^club:[0-9]{1,18}$/.test(from)) ? { from } : {}
}

const bookRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/book/$id',
  validateSearch: bookSearch,
  beforeLoad: requireSession,
  component: BookRoute,
})
const editBookRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/book/$id/edit',
  validateSearch: bookSearch,
  beforeLoad: requireSession,
  component: EditBookRoute,
})
const addRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/add',
  beforeLoad: requireSession,
  validateSearch: (search: Record<string, unknown>): { isbn?: string } =>
    typeof search.isbn === 'string' && search.isbn !== '' ? { isbn: search.isbn } : {},
  component: AddRoute,
})
type ManualAddSearch = { isbn?: string; series?: string; seriesNumber?: string; authors?: string }
/** ?isbn=…, or a series' missing book: ?series=Dune&seriesNumber=3&authors=… ("3" arrives as a number). */
function manualAddSearch(search: Record<string, unknown>): ManualAddSearch {
  const out: ManualAddSearch = {}
  for (const key of ['isbn', 'series', 'seriesNumber', 'authors'] as const) {
    const value = search[key]
    if ((typeof value === 'string' || typeof value === 'number') && value !== '') out[key] = String(value)
  }
  return out
}
const manualAddRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/add/manual',
  beforeLoad: requireSession,
  validateSearch: manualAddSearch,
  component: ManualAddRoute,
})
const importRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/import',
  beforeLoad: requireSession,
  component: ImportRoute,
})
const tidyRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/tidy',
  beforeLoad: requireSession,
  component: TidyRoute,
})

const challengesRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/challenges',
  beforeLoad: requireSession,
  // The challenge to open on: ?year=2025 or ?challenge=<id>; neither is today's.
  validateSearch: (search: Record<string, unknown>): { year?: number; challenge?: string } => {
    if (typeof search.challenge === 'string' && search.challenge !== '') return { challenge: search.challenge }
    const year = Number(search.year)
    return Number.isInteger(year) && year >= 1900 && year <= 9999 ? { year } : {}
  },
  component: ChallengesRoute,
})

// A year's review: ?year=2026, else this year's.
const yearReviewRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/review',
  beforeLoad: requireSession,
  validateSearch: (search: Record<string, unknown>): { year: number } => {
    const year = Number(search.year)
    return { year: Number.isInteger(year) && year >= 1900 && year <= 9999 ? year : new Date().getFullYear() }
  },
  component: YearReviewRoute,
})

// ?entry=7: a notification about friends' activity that day opens the feed at that entry.
const communityRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/community',
  beforeLoad: requireSession,
  validateSearch: (search: Record<string, unknown>): { entry?: number } => {
    const entry = Number(search.entry)
    return Number.isSafeInteger(entry) && entry > 0 ? { entry } : {}
  },
  component: CommunityFeedRoute,
})

const activityEntryRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/community/activity/$id',
  beforeLoad: requireSession,
  component: ActivityEntryRoute,
})

const clubsRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/community/clubs',
  beforeLoad: requireSession,
  component: () => <CommunityRoutePage><ClubsPage /></CommunityRoutePage>,
})

const clubRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/community/club/$id',
  beforeLoad: requireSession,
  component: ClubRoute,
})

// Open to everyone: a guest has no account yet.
const inviteRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/invite/$code',
  component: InviteRoute,
})

const peopleRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/community/people',
  beforeLoad: requireSession,
  component: () => <CommunityRoutePage><PeoplePage /></CommunityRoutePage>,
})

const personRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/community/person/$id',
  beforeLoad: requireSession,
  component: PersonRoute,
})

const accountRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/community/account',
  beforeLoad: requireSession,
  component: () => <CommunityRoutePage><AccountPage /></CommunityRoutePage>,
})

const physicalRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/physical',
  beforeLoad: requireSession,
  component: PhysicalRoute,
})

const newBookcaseRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/physical/new',
  beforeLoad: requireSession,
  component: () => <BookcaseEditRoute id={null} />,
})

const unplacedRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/physical/unplaced',
  beforeLoad: requireSession,
  component: WithoutPlaceRoute,
})

const bookcaseRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/physical/$id',
  beforeLoad: requireSession,
  component: BookcaseRoute,
})

const shelfRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/physical/shelf/$shelfId',
  beforeLoad: requireSession,
  component: ShelfRoute,
})
const shelfScanRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/physical/shelf/$shelfId/scan',
  beforeLoad: requireSession,
  component: ShelfScanRoute,
})
const readerRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/book/$id/read',
  beforeLoad: requireSession,
  component: ReaderRoute,
})
const scanRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/scan',
  beforeLoad: requireSession,
  component: ScanRoute,
})

const editBookcaseRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/physical/$id/edit',
  beforeLoad: requireSession,
  component: function EditBookcase() {
    const { id } = editBookcaseRoute.useParams()
    return <BookcaseEditRoute id={id} />
  },
})

const newsRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/news',
  beforeLoad: requireSession,
  component: NewsRoute,
})

const quotesRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/quotes',
  beforeLoad: requireSession,
  component: QuotesRoute,
})

const notificationsRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/notifications',
  beforeLoad: requireSession,
  component: NotificationsRoute,
})

const favouriteAuthorsRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/favourite-authors',
  beforeLoad: requireSession,
  component: FavouriteAuthorsRoute,
})

const favouritePublishersRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/favourite-publishers',
  beforeLoad: requireSession,
  component: FavouritePublishersRoute,
})

const releasesRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/releases',
  beforeLoad: requireSession,
  // A listed book to open on: ?month=2026-11&book=<id>, both or neither.
  validateSearch: (search: Record<string, unknown>): { month?: string; book?: string } =>
    typeof search.month === 'string' && (typeof search.book === 'string' || typeof search.book === 'number')
      ? { month: search.month, book: String(search.book) } : {},
  component: ReleasesRoute,
})

const brainshelfRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/brainshelf',
  component: lazyScreens.Layout,
  beforeLoad: requireSession,
})

const routeTree = rootRoute.addChildren([signInRoute, libraryRoute, bookRoute, editBookRoute, addRoute, manualAddRoute, importRoute, tidyRoute, challengesRoute, yearReviewRoute, communityRoute, activityEntryRoute, clubsRoute, clubRoute, inviteRoute, peopleRoute, personRoute, accountRoute, newsRoute, releasesRoute, notificationsRoute, favouriteAuthorsRoute, favouritePublishersRoute, quotesRoute, physicalRoute, newBookcaseRoute, unplacedRoute, bookcaseRoute, shelfRoute, shelfScanRoute, scanRoute, editBookcaseRoute, readerRoute, brainshelfPages(brainshelfRoute)])

const router = createRouter({
  routeTree,
  basepath: import.meta.env.BASE_URL.replace(/\/$/, ''),
  context: { signedIn: false },
  // A new page opens at its top, not as far down as the last one was; Back returns to where the list was left.
  scrollRestoration: true,
})

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof router
  }
  interface HistoryState {
    stepsToLibrary?: number
  }
}

type AppProps = {
  /** The cloud library of an account; the real one unless a test brings its own. */
  createApi?: (owner: string) => SyncApi
}

export function App({ createApi = (owner) => createSupabaseSyncApi(supabase, owner) }: AppProps = {}) {
  const { session, loading } = useSession()
  const userId = session?.user.id ?? null
  // One store for the signed-in account; closed on sign-out and when the account changes.
  const { store, error, notice } = useLibraryStore(userId, (id) => new LibraryStore({ api: createApi(id), owner: id }))
  // Posts this account's changes to the community like the phone does; one per open library.
  const [publisher, setPublisher] = useState<Publisher | null>(null)
  useEffect(() => {
    if (!store) return
    const next = new Publisher({
      store,
      client: supabase,
      owner: userId ?? '',
      // Friends see a shared book's cover photo through a public copy of it.
      ...photoCopies(supabase.storage, userId ?? '', (id) => store.bookTimes(id).cover_url ?? 0),
      readSharing: async () => {
        try {
          const { data, error } = await supabase.from('profiles').select('share_activity').eq('id', userId ?? '').maybeSingle()
          // No profile yet: nothing is shared.
          return error ? 'unknown' : data?.share_activity === true
        } catch {
          return 'unknown'
        }
      },
      currentOwner: async () => {
        try {
          const { data, error } = await supabase.auth.getSession()
          // A failed read (offline, a refresh that didn't work) says nothing about who is signed in.
          return error ? 'unknown' : (data.session?.user.id ?? null)
        } catch {
          return 'unknown'
        }
      },
    })
    let live = true
    void next.start().then(() => {
      if (!live) return
      setPublisher(next)
      // First the clean-up: a copy on its list may be one the repair makes again.
      void createCommunityApi(supabase, userId ?? '').removeUnusedCopies().then(() => next.repairPhotoCovers())
    })
    return () => {
      live = false
      next.stop()
      setPublisher(null)
    }
  }, [store, userId])
  useWarnBeforeClosing(store, publisher)
  // Whose cover photos to show, and where they are kept.
  const covers = useMemo(() => (userId ? { owner: userId, storage: supabase.storage } : null), [userId])
  // Cover links that may stop working, or that friends can't see, become own photos (as on Android).
  useEffect(() => {
    if (store && covers) return keepCoversOf(store, covers.owner, covers.storage)
  }, [store, covers])

  if (loading) return <p className="loading">Loading…</p>
  if (session && !store) {
    return error ? (
      <main>
        <p className="error" role="alert">
          {error}
        </p>
        <button type="button" onClick={() => void signOut()}>
          Sign out
        </button>
      </main>
    ) : (
      <>
        <p className="loading">Loading…</p>
        {notice && <p role="alert">{notice}</p>}
      </>
    )
  }
  return (
    <StoreContext.Provider value={store}>
      <SharingContext.Provider value={publisher}>
        <CoverContext.Provider value={covers}>
          <AccountEmailContext.Provider value={session?.user.email ?? null}>
            <RouterProvider key={session ? 'in' : 'out'} router={router} context={{ signedIn: session !== null }} />
          </AccountEmailContext.Provider>
        </CoverContext.Provider>
      </SharingContext.Provider>
    </StoreContext.Provider>
  )
}
