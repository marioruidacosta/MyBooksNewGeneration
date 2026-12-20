import { render } from '@testing-library/react'
import { RouterProvider, createMemoryHistory, createRootRoute, createRouter } from '@tanstack/react-router'
import type { BoardApi } from './api/board'
import type { PlayApi } from './api/play'
import { brainshelfRoutes } from './routes'
import { BrainshelfContext } from './services'
import { fakeServices } from './test-fakes'
import { eagerScreens } from './test-screens'

/** The whole section at `/brainshelf` + [route] (e.g. `/play/2026-12-14/glyph`), as Libravio routes it. */
export function renderAt(route: string, fakes: { play: PlayApi; board?: BoardApi; now?: () => Date }) {
  const root = createRootRoute()
  const router = createRouter({
    routeTree: root.addChildren([brainshelfRoutes(root, eagerScreens)]),
    history: createMemoryHistory({ initialEntries: [`/brainshelf${route === '/' ? '' : route}`] }),
  })
  return { ...render(<BrainshelfContext.Provider value={fakeServices(fakes)}><RouterProvider router={router} /></BrainshelfContext.Provider>), router }
}
