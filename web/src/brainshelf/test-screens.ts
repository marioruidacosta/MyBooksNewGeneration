import type { BrainshelfScreens } from './routes'
import { BrainshelfLayout } from './BrainshelfLayout'
import { AboutScreen } from './screens/about/AboutScreen'
import { BoardScreen } from './screens/board/BoardScreen'
import { PuzzleRoute } from './screens/puzzle/PuzzleRoute'
import { PracticeDayScreen, PracticeScreen } from './screens/today/PracticeScreen'
import { TodayScreen } from './screens/today/TodayScreen'

/** The screens loaded up front, so a test's first render does not wait for a lazy import. */
export const eagerScreens: BrainshelfScreens = {
  Layout: BrainshelfLayout, Today: TodayScreen, Practice: PracticeScreen, PracticeDay: PracticeDayScreen,
  Puzzle: PuzzleRoute, Board: BoardScreen, About: AboutScreen,
}
