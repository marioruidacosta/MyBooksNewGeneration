import { createRoute, type AnyRoute } from '@tanstack/react-router'
import { BrainshelfLayout } from './BrainshelfLayout'
import { AboutScreen } from './screens/about/AboutScreen'
import { BoardScreen } from './screens/board/BoardScreen'
import { PuzzleRoute } from './screens/puzzle/PuzzleRoute'
import { PracticeDayScreen, PracticeScreen } from './screens/today/PracticeScreen'
import { TodayScreen } from './screens/today/TodayScreen'

/** The pages under the `/brainshelf` [section] route. */
export function brainshelfPages<S extends AnyRoute>(section: S) {
  return section.addChildren([
    createRoute({ getParentRoute: () => section, path: '/', component: TodayScreen }),
    createRoute({ getParentRoute: () => section, path: '/practice', component: PracticeScreen }),
    createRoute({ getParentRoute: () => section, path: '/practice/$date', component: PracticeDayScreen }),
    createRoute({ getParentRoute: () => section, path: '/play/$date/$kind', component: PuzzleRoute }),
    createRoute({ getParentRoute: () => section, path: '/board', component: BoardScreen }),
    createRoute({ getParentRoute: () => section, path: '/about', component: AboutScreen }),
  ])
}

/** `/brainshelf` and its pages under [parent], unguarded; the app adds its own sign-in guard. */
export function brainshelfRoutes<P extends AnyRoute>(parent: P) {
  return brainshelfPages(createRoute({ getParentRoute: () => parent, path: '/brainshelf', component: BrainshelfLayout }))
}
