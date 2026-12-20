import { useSyncExternalStore } from 'react'
import { BRAINSHELF_LOOK_EVENT, BRAINSHELF_LOOK_KEY, loadBrainshelfLook, type BrainshelfLook } from './appearance'

function subscribe(onChange: () => void): () => void {
  const onStorage = (e: StorageEvent) => {
    if (e.key === BRAINSHELF_LOOK_KEY || e.key === null) onChange()
  }
  window.addEventListener(BRAINSHELF_LOOK_EVENT, onChange)
  window.addEventListener('storage', onStorage)
  return () => {
    window.removeEventListener(BRAINSHELF_LOOK_EVENT, onChange)
    window.removeEventListener('storage', onStorage)
  }
}

/** The Brainshelf look, kept current when it is chosen here or in another tab. */
export function useBrainshelfLook(): BrainshelfLook {
  return useSyncExternalStore(subscribe, loadBrainshelfLook, () => 'arcade')
}
