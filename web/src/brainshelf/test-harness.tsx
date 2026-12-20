import type { ReactNode } from 'react'
import type { BoardApi } from './api/board'
import type { PlayApi } from './api/play'
import { BrainshelfContext } from './services'
import { fakeServices } from './test-fakes'

type Fakes = { play: PlayApi; board?: BoardApi; now?: () => Date }

/** The services only, for hooks and single components. */
export function Harness({ children, ...fakes }: Fakes & { children: ReactNode }) {
  return <BrainshelfContext.Provider value={fakeServices(fakes)}>{children}</BrainshelfContext.Provider>
}
