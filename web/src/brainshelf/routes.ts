import { createRoute, lazyRouteComponent, type AnyRoute, type RouteComponent } from '@tanstack/react-router'

/** The section's page components; the app loads them lazily, tests hand in the modules themselves. */
export type BrainshelfScreens = Record<'Layout' | 'Today' | 'Practice' | 'PracticeDay' | 'Puzzle' | 'Board' | 'About', RouteComponent>

// Loaded on first visit, like Libravio's other pages, so the library doesn't carry the game.
export const lazyScreens: BrainshelfScreens = {
  Layout: lazyRouteComponent(() => import('./BrainshelfLayout'), 'BrainshelfLayout'),
  Today: lazyRouteComponent(() => import('./screens/today/TodayScreen'), 'TodayScreen'),
  Practice: lazyRouteComponent(() => import('./screens/today/PracticeScreen'), 'PracticeScreen'),
  PracticeDay: lazyRouteComponent(() => import('./screens/today/PracticeScreen'), 'PracticeDayScreen'),
  Puzzle: lazyRouteComponent(() => import('./screens/puzzle/PuzzleRoute'), 'PuzzleRoute'),
  Board: lazyRouteComponent(() => import('./screens/board/BoardScreen'), 'BoardScreen'),
  About: lazyRouteComponent(() => import('./screens/about/AboutScreen'), 'AboutScreen'),
}

/** The pages under the `/brainshelf` [section] route. */
export function brainshelfPages<S extends AnyRoute>(section: S, screens: BrainshelfScreens = lazyScreens) {
  return section.addChildren([
    createRoute({ getParentRoute: () => section, path: '/', component: screens.Today }),
    createRoute({ getParentRoute: () => section, path: '/practice', component: screens.Practice }),
    createRoute({ getParentRoute: () => section, path: '/practice/$date', component: screens.PracticeDay }),
    createRoute({ getParentRoute: () => section, path: '/play/$date/$kind', component: screens.Puzzle }),
    createRoute({ getParentRoute: () => section, path: '/board', component: screens.Board }),
    createRoute({ getParentRoute: () => section, path: '/about', component: screens.About }),
  ])
}

/** `/brainshelf` and its pages under [parent], unguarded; the app adds its own sign-in guard. */
export function brainshelfRoutes<P extends AnyRoute>(parent: P, screens: BrainshelfScreens = lazyScreens) {
  return brainshelfPages(createRoute({ getParentRoute: () => parent, path: '/brainshelf', component: screens.Layout }), screens)
}
