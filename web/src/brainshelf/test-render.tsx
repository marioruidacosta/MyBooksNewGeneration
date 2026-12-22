import { render } from '@testing-library/react'
import { RouterProvider, createMemoryHistory, createRootRoute, createRouter } from '@tanstack/react-router'
import type { BoardApi } from './api/board'
import type { PlayApi } from './api/play'
import { CommunityContext, type Community } from '../community/useCommunity'
import { brainshelfRoutes } from './routes'
import { BrainshelfContext } from './services'
import { fakeServices } from './test-fakes'
import { eagerScreens } from './test-screens'

/** The whole section at `/brainshelf` + [route] (e.g. `/play/2026-12-14/glyph`), as Libravio routes it. */
export function renderAt(route: string, fakes: { play: PlayApi; board?: BoardApi; now?: () => Date; community?: Community }) {
  const root = createRootRoute()
  const router = createRouter({
    routeTree: root.addChildren([brainshelfRoutes(root, eagerScreens)]),
    history: createMemoryHistory({ initialEntries: [`/brainshelf${route === '/' ? '' : route}`] }),
  })
  const app = <BrainshelfContext.Provider value={fakeServices(fakes)}><RouterProvider router={router} /></BrainshelfContext.Provider>
  return { ...render(fakes.community ? <CommunityContext.Provider value={fakes.community}>{app}</CommunityContext.Provider> : app), router }
}
