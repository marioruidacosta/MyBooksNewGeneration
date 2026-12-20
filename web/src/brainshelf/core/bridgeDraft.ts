export const MAX_LINKS = 4

/** The Bridge chain being built: start, up to MAX_LINKS added words, ideally ending at target. */
export type BridgeDraft = { start: string; target: string; words: string[] }

export function bridgeDraft(start: string, target: string): BridgeDraft {
  return { start, target, words: [start] }
}

export const links = (d: BridgeDraft): number => d.words.length - 1

export const lastWord = (d: BridgeDraft): string => d.words[d.words.length - 1]

export const isComplete = (d: BridgeDraft): boolean => lastWord(d) === d.target

export const canAdd = (d: BridgeDraft): boolean => !isComplete(d) && links(d) < MAX_LINKS

export function addWord(d: BridgeDraft, word: string): BridgeDraft {
  if (!canAdd(d)) throw new Error('chain is full or complete')
  if (d.words.includes(word)) throw new Error(`${word} is already in the chain`)
  return { ...d, words: [...d.words, word] }
}

export function undo(d: BridgeDraft): BridgeDraft {
  return d.words.length > 1 ? { ...d, words: d.words.slice(0, -1) } : d
}
