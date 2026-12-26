import type { Network, SunburstBy } from './libraryMap'
import type { Camera } from './networkStage'

export type LibraryView = 'cases' | 'network' | 'sunburst'

/** Where the reader is in the two drawings, to be back there after opening a book. The views write in it as they go. */
export type MapSpot = {
  view: LibraryView
  network: { drawn: { of: string; net: Network } | null; camera: Camera | null; selected: string | null; alone: boolean }
  sunburst: { by: SunburstBy; at: string | null; selected: string | null }
}

export const newSpot = (): MapSpot => ({
  view: 'cases',
  network: { drawn: null, camera: null, selected: null, alone: false },
  sunburst: { by: 'place', at: null, selected: null },
})
