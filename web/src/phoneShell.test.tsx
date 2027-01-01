import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const h = vi.hoisted(() => ({ signOut: vi.fn(() => Promise.resolve({ error: null })) }))

vi.mock('./supabase', () => ({
  supabase: {
    auth: {
      getSession: () => Promise.resolve({ data: { session: { user: { id: 'u1', email: 'ana@example.com' } } }, error: null }),
      onAuthStateChange: () => ({ data: { subscription: { unsubscribe: () => {} } } }),
      signOut: h.signOut,
    },
    storage: {},
  },
}))

import { App } from './App'
import { rowKey, type SyncApi } from './sync/api'
import { bookToFields } from './sync/codec'
import type { Book, SyncRow } from './sync/model'
import { clearMedia, setPhone } from './test-media'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}

beforeEach(() => {
  globalThis.indexedDB = new IDBFactory()
  window.localStorage.clear()
  window.history.pushState({}, '', '/MyBooksNewGeneration/app/')
})
afterEach(() => clearMedia())

describe('the phone layout', () => {
  it('theBottomBarReachesEveryPage', async () => {
    setPhone(true)
    const user = userEvent.setup({ delay: null })
    render(<App createApi={() => api} />)

    const bar = await screen.findByRole('navigation', { name: 'Main' })
    // The top bar's six links are gone on a phone: this bar replaces them.
    expect(screen.queryByRole('navigation', { name: 'Pages' })).not.toBeInTheDocument()
    const href = (name: string) => within(bar).getByRole('link', { name }).getAttribute('href')
    expect(href('Library')).toBe('/MyBooksNewGeneration/app/')
    expect(href('Add')).toBe('/MyBooksNewGeneration/app/add')
    expect(href('Community')).toBe('/MyBooksNewGeneration/app/community')
    expect(href('New books')).toBe('/MyBooksNewGeneration/app/releases')
    // Challenges are reached from the Library's reading activity: no button of their own.
    expect(within(bar).queryByRole('link', { name: 'Challenges' })).not.toBeInTheDocument()
    expect(within(bar).getAllByRole('link').map((l) => l.textContent?.trim())).toEqual(['Library', 'Add', 'New books', 'Community'])
    // The page being shown is marked, for assistive technology and for the eye.
    expect(within(bar).getByRole('link', { name: 'Library' })).toHaveAttribute('aria-current', 'page')

    // The rest is under More: the news, Import, Tidy up, the theme and signing out.
    const more = within(bar).getByRole('button', { name: 'More' })
    expect(more).toHaveAttribute('aria-expanded', 'false')
    await user.click(more)
    expect(more).toHaveAttribute('aria-expanded', 'true')
    const menu = screen.getByRole('dialog', { name: 'More' })
    expect(within(menu).queryByRole('link', { name: 'Year in books' })).not.toBeInTheDocument()
    expect(within(menu).getByRole('link', { name: 'Physical library' }).getAttribute('href')).toBe('/MyBooksNewGeneration/app/physical')
    expect(within(menu).getByRole('link', { name: 'Book news' }).getAttribute('href')).toBe('/MyBooksNewGeneration/app/news')
    expect(within(menu).getByRole('link', { name: 'Import' }).getAttribute('href')).toBe('/MyBooksNewGeneration/app/import')
    expect(within(menu).getByRole('link', { name: 'Tidy up' }).getAttribute('href')).toBe('/MyBooksNewGeneration/app/tidy')
    expect(within(menu).getByLabelText('Theme')).toBeInTheDocument()
    await user.click(within(menu).getByRole('button', { name: 'Sign out' }))
    expect(h.signOut).toHaveBeenCalled()
  })

  it('moreListsItsPagesInOrder', async () => {
    setPhone(true)
    const user = userEvent.setup({ delay: null })
    render(<App createApi={() => api} />)
    const bar = await screen.findByRole('navigation', { name: 'Main' })
    await user.click(within(bar).getByRole('button', { name: 'More' }))
    const menu = screen.getByRole('dialog', { name: 'More' })
    expect(within(menu).getAllByRole('link').map((l) => l.textContent?.trim())).toEqual([
      'Physical library', 'Book news', 'Quotes', 'Brainshelf', 'Import', 'Tidy up',
    ])
    expect(within(menu).getByRole('link', { name: 'Brainshelf' }).getAttribute('href')).toBe('/MyBooksNewGeneration/app/brainshelf')
    // Who is signed in is the top bar's picture; the sheet starts straight with its pages.
    expect(menu.firstElementChild).toHaveTextContent('Physical library')
    expect(menu).not.toHaveTextContent('ana@example.com')
    // Then the theme, then signing out, last.
    const theme = within(menu).getByText('Theme')
    const signOut = within(menu).getByRole('button', { name: 'Sign out' })
    expect(within(menu).getByRole('link', { name: 'Tidy up' }).compareDocumentPosition(theme) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(theme.compareDocumentPosition(signOut) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })

  it('theMoreMenuClosesOnEscapeAndWhenAPageIsChosen', async () => {
    setPhone(true)
    const user = userEvent.setup({ delay: null })
    render(<App createApi={() => api} />)
    const bar = await screen.findByRole('navigation', { name: 'Main' })
    await user.click(within(bar).getByRole('button', { name: 'More' }))
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('dialog', { name: 'More' })).not.toBeInTheDocument()

    await user.click(within(bar).getByRole('button', { name: 'More' }))
    await user.click(within(screen.getByRole('dialog', { name: 'More' })).getByRole('link', { name: 'Import' }))
    expect(screen.queryByRole('dialog', { name: 'More' })).not.toBeInTheDocument()
    expect(await screen.findByRole('heading', { level: 1, name: /Import/ })).toBeInTheDocument()
    // The bar is still there, and More says it holds the page being shown.
    expect(within(screen.getByRole('navigation', { name: 'Main' })).getByRole('button', { name: 'More' })).toHaveAttribute('data-current', 'true')
  })

  it('theMoreSheetTakesFocusKeepsTabInsideAndGivesFocusBack', async () => {
    setPhone(true)
    const user = userEvent.setup({ delay: null })
    render(<App createApi={() => api} />)
    const bar = await screen.findByRole('navigation', { name: 'Main' })
    const more = within(bar).getByRole('button', { name: 'More' })

    await user.click(more)
    const menu = screen.getByRole('dialog', { name: 'More' })
    expect(within(menu).getByRole('link', { name: 'Physical library' })).toHaveFocus()

    // Tab never leaves the sheet: from the last item it wraps to the first, and back.
    await user.tab({ shift: true })
    expect(within(menu).getByRole('button', { name: 'Sign out' })).toHaveFocus()
    await user.tab()
    expect(within(menu).getByRole('link', { name: 'Physical library' })).toHaveFocus()

    // Escape, and a tap outside, return focus to More.
    await user.keyboard('{Escape}')
    expect(more).toHaveFocus()
    await user.click(more)
    await user.click(document.querySelector('.more-backdrop') as HTMLElement)
    expect(screen.queryByRole('dialog', { name: 'More' })).not.toBeInTheDocument()
    expect(more).toHaveFocus()

    // Choosing a page leaves focus somewhere that still exists: the new page's heading.
    await user.click(more)
    await user.click(within(screen.getByRole('dialog', { name: 'More' })).getByRole('link', { name: 'Tidy up' }))
    await vi.waitFor(() => expect(screen.getByRole('heading', { level: 1 })).toHaveFocus())
    expect(document.body).not.toHaveFocus()
  })

  it('moreHoldsQuotes', async () => {
    setPhone(true)
    window.history.pushState({}, '', '/MyBooksNewGeneration/app/quotes')
    render(<App createApi={() => api} />)
    const bar = await screen.findByRole('navigation', { name: 'Main' })
    expect(within(bar).getByRole('button', { name: 'More' })).toHaveAttribute('data-current', 'true')
  })

  it('moreHoldsBrainshelfAndItsPuzzles', async () => {
    setPhone(true)
    window.history.pushState({}, '', '/MyBooksNewGeneration/app/brainshelf/board')
    render(<App createApi={() => api} />)
    const bar = await screen.findByRole('navigation', { name: 'Main' })
    expect(within(bar).getByRole('button', { name: 'More' })).toHaveAttribute('data-current', 'true')
  })

  it('newBooksHasItsOwnButton', async () => {
    setPhone(true)
    window.history.pushState({}, '', '/MyBooksNewGeneration/app/releases')
    render(<App createApi={() => api} />)
    const bar = await screen.findByRole('navigation', { name: 'Main' })
    expect(within(bar).getByRole('link', { name: 'New books' })).toHaveAttribute('aria-current', 'page')
    expect(within(bar).getByRole('button', { name: 'More' })).not.toHaveAttribute('data-current')
  })

  it('choosingNewsFromTheSheetPutsFocusOnTheNewPage', async () => {
    setPhone(true)
    const user = userEvent.setup({ delay: null })
    render(<App createApi={() => api} />)
    const bar = await screen.findByRole('navigation', { name: 'Main' })
    await user.click(within(bar).getByRole('button', { name: 'More' }))
    await user.click(within(screen.getByRole('dialog', { name: 'More' })).getByRole('link', { name: 'Book news' }))
    await vi.waitFor(() => expect(screen.getByRole('heading', { level: 1, name: 'Book news' })).toHaveFocus())
  })

  it('theSearchTheBellAndThePictureSitTogether', async () => {
    for (const phone of [true, false]) {
      setPhone(phone)
      const { unmount } = render(<App createApi={() => api} />)
      const search = await screen.findByRole('button', { name: 'Search for a book' })
      const tools = search.closest('.app-bar__tools')
      expect(tools).not.toBeNull()
      // Jump, then the bell, then the picture; all is well, so no "Saved" between them.
      const bell = within(tools as HTMLElement).getByRole('button', { name: /^Notifications/ })
      const me = within(tools as HTMLElement).getByRole('button', { name: /^Your account/ })
      expect(search.compareDocumentPosition(bell) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
      expect(bell.compareDocumentPosition(me) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
      expect(screen.queryByText('Saved')).not.toBeInTheDocument()
      // The theme is not in the bar: the phone has it under More, a computer in the picture's menu.
      expect(screen.queryByLabelText('Theme')).not.toBeInTheDocument()
      unmount()
    }
  })

  it('theJumpBoxStaysReachableWithASearchIconInsteadOfTheKeyHint', async () => {
    setPhone(true)
    render(<App createApi={() => api} />)
    expect(await screen.findByRole('button', { name: 'Search for a book' })).toBeInTheDocument()
    expect(screen.queryByText(/Ctrl K|⌘ K/)).not.toBeInTheDocument()
  })

  it('theWideTopBarHoldsFourPagesAndMore', async () => {
    setPhone(false)
    render(<App createApi={() => api} />)
    const pages = await screen.findByRole('navigation', { name: 'Pages' })
    expect(within(pages).getAllByRole('link').map((a) => a.textContent)).toEqual(['Library', 'Add a book', 'New books', 'Community'])
    expect(within(pages).getByRole('button', { name: 'More' })).toHaveAttribute('aria-expanded', 'false')
    expect(screen.queryByRole('navigation', { name: 'Main' })).not.toBeInTheDocument()
    expect(screen.getByText(/Ctrl K|⌘ K/)).toBeInTheDocument()
    expect(screen.queryByRole('combobox', { name: 'Theme' })).not.toBeInTheDocument()
  })

  it('theWideMoreListsChallengesFirstThenThePhonesPages', async () => {
    setPhone(false)
    const user = userEvent.setup({ delay: null })
    render(<App createApi={() => api} />)
    const pages = await screen.findByRole('navigation', { name: 'Pages' })
    await user.click(within(pages).getByRole('button', { name: 'More' }))
    const panel = screen.getByLabelText('More pages')
    expect(within(panel).getAllByRole('link').map((a) => a.textContent)).toEqual([
      'Challenges', 'Physical library', 'Book news', 'Quotes', 'Brainshelf', 'Import', 'Tidy up',
    ])
    expect(within(panel).getByRole('link', { name: 'Brainshelf' }).getAttribute('href')).toBe('/MyBooksNewGeneration/app/brainshelf')
  })

  it('theWideMorePointsAtItsPanelOnlyWhileOpenAndClosesWhenTabLeavesIt', async () => {
    setPhone(false)
    const user = userEvent.setup({ delay: null })
    render(<App createApi={() => api} />)
    const pages = await screen.findByRole('navigation', { name: 'Pages' })
    const more = within(pages).getByRole('button', { name: 'More' })
    expect(more).not.toHaveAttribute('aria-controls')
    await user.click(more)
    const panel = screen.getByLabelText('More pages')
    expect(more.getAttribute('aria-controls')).toBe(panel.id)
    // Tab through More's seven pages, then once more: focus has left, so the panel closes.
    for (let i = 0; i < 8; i++) await user.tab()
    expect(screen.queryByLabelText('More pages')).not.toBeInTheDocument()
  })

  it('theWideMoreClosesOnEscapeOnASecondClickOutsideAndWhenAPageIsChosen', async () => {
    setPhone(false)
    const user = userEvent.setup({ delay: null })
    render(<App createApi={() => api} />)
    const pages = await screen.findByRole('navigation', { name: 'Pages' })
    const more = within(pages).getByRole('button', { name: 'More' })
    await user.click(more)
    await user.keyboard('{Escape}')
    expect(screen.queryByLabelText('More pages')).not.toBeInTheDocument()
    expect(more).toHaveFocus()
    await user.click(more)
    await user.click(more)
    expect(screen.queryByLabelText('More pages')).not.toBeInTheDocument()
    await user.click(more)
    await user.click(document.body)
    expect(screen.queryByLabelText('More pages')).not.toBeInTheDocument()
    await user.click(more)
    await user.click(within(screen.getByLabelText('More pages')).getByRole('link', { name: 'Import' }))
    expect(screen.queryByLabelText('More pages')).not.toBeInTheDocument()
    expect(await screen.findByRole('heading', { level: 1, name: /Import/ })).toBeInTheDocument()
    expect(more).toHaveAttribute('data-current', 'true')
    // A page deeper under a More item still marks More.
    await user.click(more)
    await user.click(within(screen.getByLabelText('More pages')).getByRole('link', { name: 'Brainshelf' }))
    await user.click(within(await screen.findByRole('navigation', { name: 'Brainshelf' })).getByRole('link', { name: 'Board' }))
    expect(more).toHaveAttribute('data-current', 'true')
  })
})

describe('going back from a book', () => {
  const stoner: Book = {
    id: 'b1', isbn: null, title: 'Stoner', authors: 'John Williams', publisher: null, publishedYear: null, pageCount: null,
    coverUrl: null, description: null, status: 'READ', rating: null, notes: '', dateAdded: 1, dateRead: null, dateStarted: null,
    currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null, lentTo: null, lentOn: null,
    shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false,
  }
  const bookcase = JSON.stringify({ v: 1, name: 'By the window', room: 'Living room', columns: [{ id: 'c', shelves: ['s1'] }] })
  const apiWith = (book: Book): SyncApi => {
    const fields = bookToFields(book)
    const rows: SyncRow[] = [
      { table: 'books', id: book.id, fields, times: Object.fromEntries(Object.keys(fields).map((f) => [f, 1])), seq: 1 },
      { table: 'prefs', id: 'bookcase.w', fields: { value: bookcase, deleted: false }, times: { value: 1, deleted: 1 }, seq: 2 },
    ]
    return { ...api, pull: async (after) => (after === 0 ? { rows, last: 2 } : { rows: [], last: after }) }
  }

  it('aBookOpenedFromAShelfGoesBackToIt', async () => {
    window.history.pushState({}, '', '/MyBooksNewGeneration/app/physical/shelf/s1')
    const user = userEvent.setup({ delay: null })
    render(<App createApi={() => apiWith({ ...stoner, shelfId: 's1', shelfPosition: 1 })} />)
    await user.click(await screen.findByRole('button', { name: /^Stoner/ }))
    await user.click(await screen.findByRole('button', { name: 'Back to the shelf' }))
    expect(await screen.findByRole('heading', { name: 'Shelf A1' })).toBeInTheDocument()
  })

  it('aBookOpenedFromWithoutAPlaceGoesBackToIt', async () => {
    window.history.pushState({}, '', '/MyBooksNewGeneration/app/physical/unplaced')
    const user = userEvent.setup({ delay: null })
    render(<App createApi={() => apiWith(stoner)} />)
    await user.click(await screen.findByRole('button', { name: /^Stoner/ }))
    await user.click(await screen.findByRole('button', { name: 'Back to Without a place' }))
    expect(await screen.findByRole('heading', { name: 'Without a place' })).toBeInTheDocument()
  })

  it('aBookFoundInThePhysicalLibraryGoesBackToTheSearch', async () => {
    window.history.pushState({}, '', '/MyBooksNewGeneration/app/physical')
    const user = userEvent.setup({ delay: null })
    render(<App createApi={() => apiWith({ ...stoner, shelfId: 's1', shelfPosition: 1 })} />)
    await user.type(await screen.findByLabelText('Find a book by title or author'), 'stoner')
    await user.click(await screen.findByRole('button', { name: /^Stoner/ }))
    await user.click(await screen.findByRole('button', { name: 'Back to Physical library' }))
    expect(await screen.findByLabelText('Find a book by title or author')).toHaveValue('stoner')
    expect(await screen.findByText(/Shelf A1 · 1st from the left/)).toBeInTheDocument()
  })

  it('aBookOpensAtTheTopOfItsPage', async () => {
    // Scrolled down a list, the book page opened as far down as the list had been.
    window.history.pushState({}, '', '/MyBooksNewGeneration/app/physical/unplaced')
    const scrollTo = vi.spyOn(window, 'scrollTo').mockImplementation(() => {})
    const user = userEvent.setup({ delay: null })
    render(<App createApi={() => apiWith(stoner)} />)
    const open = await screen.findByRole('button', { name: /^Stoner/ })
    scrollTo.mockClear()
    await user.click(open)
    await screen.findByRole('button', { name: 'Back to Without a place' })
    await vi.waitFor(() => expect(scrollTo).toHaveBeenCalledWith(expect.objectContaining({ top: 0 })))
  })

  it('aBookOpenedFromTidyUpGoesBackToIt', async () => {
    window.history.pushState({}, '', '/MyBooksNewGeneration/app/tidy')
    const user = userEvent.setup({ delay: null })
    render(<App createApi={() => apiWith(stoner)} />)
    await user.click(await screen.findByRole('button', { name: /^Stoner/ }))
    await user.click(await screen.findByRole('button', { name: 'Back to Tidy up' }))
    expect(await screen.findByRole('heading', { name: 'Tidy up' })).toBeInTheDocument()
  })

  it('aBookOpenedFromQuotesGoesBackToThemWithTheSearch', async () => {
    window.history.pushState({}, '', '/MyBooksNewGeneration/app/quotes')
    const user = userEvent.setup({ delay: null })
    const base = apiWith(stoner)
    const quote = { book_id: 'b1', text: 'A lifelong quiet.', page: null, date_added: 5, position: null, deleted: false }
    const withQuote: SyncApi = {
      ...base,
      pull: async (after) => {
        const page = await base.pull(after, 1000)
        if (after !== 0) return page
        const times = Object.fromEntries(Object.keys(quote).map((f) => [f, 1]))
        return { rows: [...page.rows, { table: 'quotes', id: 'q1', fields: quote, times, seq: 3 }], last: 3 }
      },
    }
    render(<App createApi={() => withQuote} />)
    await user.type(await screen.findByRole('searchbox', { name: 'Search words, book or author' }), 'quiet')
    await user.click(await screen.findByRole('button', { name: 'Stoner' }))
    await user.click(await screen.findByRole('button', { name: 'Back to Quotes' }))
    expect(await screen.findByRole('searchbox', { name: 'Search words, book or author' })).toHaveValue('quiet')
  })

  it.each([
    ['club:3', 'Back to the club', '/community/club/3'],
    ['community', 'Back to the community', '/community'],
  ])('aBookOpenedFrom %s GoesBackThere', async (from, label, path) => {
    window.history.pushState({}, '', `/MyBooksNewGeneration/app/book/b1?from=${from}`)
    const user = userEvent.setup({ delay: null })
    render(<App createApi={() => apiWith(stoner)} />)
    await user.click(await screen.findByRole('button', { name: label }))
    await waitFor(() => expect(window.location.pathname).toBe(`/MyBooksNewGeneration/app${path}`))
  })

  describe('back to the library', () => {
    const visit = () => (window.history.state as { __TSR_key?: string } | null)?.__TSR_key
    const inLibrary = () => screen.findByRole('searchbox', { name: 'Search' })
    const seriesOfTwo: SyncApi = {
      ...api,
      pull: async (after) => after > 0 ? { rows: [], last: after } : {
        rows: [{ ...stoner, series: 'Plains', seriesNumber: '1' }, { ...stoner, id: 'b2', title: 'Augustus', series: 'Plains', seriesNumber: '2' }].map((b, i) => {
          const fields = bookToFields(b)
          return { table: 'books', id: b.id, fields, times: Object.fromEntries(Object.keys(fields).map((f) => [f, 1])), seq: i + 1 }
        }),
        last: 2,
      },
    }
    /** The library opened with both books, and which visit to it this is. */
    const openLibrary = async () => {
      // As the router marks the page a visit starts on.
      window.history.replaceState({ __TSR_key: 'left-here', __TSR_index: 0 }, '', '/MyBooksNewGeneration/app/')
      const user = userEvent.setup({ delay: null })
      render(<App createApi={() => seriesOfTwo} />)
      await inLibrary()
      await screen.findAllByRole('link', { name: 'Stoner' })
      return { user, left: 'left-here' }
    }
    const openFromList = async (user: ReturnType<typeof userEvent.setup>) => {
      await user.click(screen.getAllByRole('link', { name: 'Stoner' })[0])
      await screen.findByRole('button', { name: 'Back to the library' })
      expect(window.location.pathname).toBe('/MyBooksNewGeneration/app/book/b1')
    }

    // The same visit, as the browser's Back: the router then scrolls it to where it was left.
    it('returnsToThePlaceItWasLeftAt', async () => {
      const { user, left } = await openLibrary()
      await openFromList(user)
      expect(visit()).not.toBe(left)
      await user.click(screen.getByRole('button', { name: 'Back to the library' }))
      await inLibrary()
      await waitFor(() => expect(visit()).toBe(left))
    })

    it('alsoFromAnotherBookOfTheSeries', async () => {
      const { user, left } = await openLibrary()
      await openFromList(user)
      await user.click(within(screen.getByRole('region', { name: 'Series' })).getByRole('button', { name: /Augustus/ }))
      await waitFor(() => expect(window.location.pathname).toBe('/MyBooksNewGeneration/app/book/b2'))
      await user.click(await screen.findByRole('button', { name: 'Back to the library' }))
      await inLibrary()
      await waitFor(() => expect(visit()).toBe(left))
    })

    it('alsoAfterEditingTheBook', async () => {
      const { user, left } = await openLibrary()
      await openFromList(user)
      await user.click(await screen.findByRole('button', { name: /^Edit/ }))
      await user.click(await screen.findByRole('button', { name: 'Cancel' }))
      await user.click(await screen.findByRole('button', { name: 'Back to the library' }))
      await inLibrary()
      await waitFor(() => expect(visit()).toBe(left))
    })

    it('alsoFromABookFoundWithTheSearch', async () => {
      const { user, left } = await openLibrary()
      await user.click(screen.getByRole('button', { name: 'Search for a book' }))
      await user.type(screen.getByRole('combobox', { name: 'Search for a book' }), 'augustus')
      await user.click(await screen.findByRole('option', { name: /Augustus/ }))
      await user.click(await screen.findByRole('button', { name: 'Back to the library' }))
      await inLibrary()
      await waitFor(() => expect(visit()).toBe(left))
    })

    it('alsoWhenTheBookIsDeleted', async () => {
      const { user, left } = await openLibrary()
      await openFromList(user)
      await user.click(within(screen.getByRole('region', { name: 'Series' })).getByRole('button', { name: /Augustus/ }))
      await waitFor(() => expect(window.location.pathname).toBe('/MyBooksNewGeneration/app/book/b2'))
      await user.click(screen.getByRole('button', { name: 'Delete book' }))
      await inLibrary()
      await waitFor(() => expect(visit()).toBe(left))
      expect(screen.queryByRole('link', { name: 'Augustus' })).not.toBeInTheDocument()
    })

    it('searchingForTheBookShownStaysOnIt', async () => {
      const { user } = await openLibrary()
      await openFromList(user)
      const shown = visit()
      await user.click(screen.getByRole('button', { name: 'Search for a book' }))
      await user.type(screen.getByRole('combobox', { name: 'Search for a book' }), 'stoner')
      await user.click(await screen.findByRole('option', { name: /Stoner/ }))
      await waitFor(() => expect(screen.queryByRole('combobox', { name: 'Search for a book' })).not.toBeInTheDocument())
      // No second visit to the same page, which the browser's Back would have to go through.
      expect(visit()).toBe(shown)
    })

    it('opensTheLibraryForABookReachedByItsLink', async () => {
      window.history.pushState({}, '', '/MyBooksNewGeneration/app/book/b1')
      const before = window.history.length
      const user = userEvent.setup({ delay: null })
      render(<App createApi={() => seriesOfTwo} />)
      await user.click(await screen.findByRole('button', { name: 'Back to the library' }))
      await inLibrary()
      expect(window.location.pathname).toBe('/MyBooksNewGeneration/app/')
      expect(window.history.length).toBe(before + 1)
    })
  })

  it('anUnknownOriginGoesBackToTheLibrary', async () => {
    window.history.pushState({}, '', '/MyBooksNewGeneration/app/book/nope?from=https://example.com')
    render(<App createApi={() => api} />)
    expect(await screen.findByRole('button', { name: 'Back to the library' })).toBeInTheDocument()
  })
})
