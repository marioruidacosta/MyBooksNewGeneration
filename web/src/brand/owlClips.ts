import type { Occasion } from './occasion'

/** The owl's movements: in the opening, when it reads (sign-in, empty screens), and on a completed challenge. */
export type OwlMove = 'turn' | 'page' | 'hop'

const STEP_MS = 40
const PAUSE_MS = 6000
const COLUMNS = 4

/**
 * Each clip (public/owl, drawn by scripts/draw-owl.py) is a grid of frames, 4 across. A step lasts 40 ms and shows a
 * frame, counted from 1, or the still picture (0). The steps are the ones in art/owl/pictures.py, whose check compares
 * them; the app's are in OwlMotion.kt.
 */
export const MOVES: Record<OwlMove, {
  steps: string
  rows: number
  /** When it starts, counted from when the owl appears. */
  startMs: number
  /** How many times it plays, 6 seconds apart. */
  plays: number
  /** Loaded later than this, it doesn't start: the opening would fade before its end. */
  latestMs?: number
}> = {
  turn: { steps: '1 2 3 4 5 6 7 8 8 8 8 8 8 7 6 5 4 3 2 1 0 0 0 9 10 11 11 10 9 0', rows: 3, startMs: 600, plays: 1, latestMs: 1200 },
  page: { steps: '1 2 3 4 5 6 7 8 9 10 0 0 0 0 0 0 0 0 0 0 0 0 11 12 13 13 12 11 0', rows: 4, startMs: 0, plays: 3 },
  hop: { steps: '1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20 21 22 23 24 25 26 27 0', rows: 7, startMs: 400, plays: 1 },
}

const framesOf = (move: OwlMove) => MOVES[move].steps.split(' ').map(Number)

/** The frame that shows [ms] after the move began, the pauses included (0 is the still owl); null once it is over. */
export function frameAt(move: OwlMove, ms: number): number | null {
  if (ms < 0) return 0
  const frames = framesOf(move)
  const play = frames.length * STEP_MS
  const turn = play + PAUSE_MS
  if (ms >= (MOVES[move].plays - 1) * turn + play) return null
  return frames[Math.floor((ms % turn) / STEP_MS)] ?? 0
}

/** How long the frame shown at [ms] stays: a step, or what is left of a pause. */
export function restAt(move: OwlMove, ms: number): number {
  const play = framesOf(move).length * STEP_MS
  const inTurn = ms % (play + PAUSE_MS)
  return inTurn < play ? STEP_MS - (inTurn % STEP_MS) : play + PAUSE_MS - inTurn
}

/** The address of a clip: dressed for [occasion], or plain. */
export const clipSrc = (move: OwlMove, occasion?: Occasion): string =>
  `${import.meta.env.BASE_URL}owl/${move}${occasion ? `-${occasion}` : ''}.webp`

/** The CSS that shows [frame] of [move]'s clip as a picture's background, filling it. */
export function frameStyle(move: OwlMove, frame: number, occasion?: Occasion) {
  const { rows } = MOVES[move]
  const column = (frame - 1) % COLUMNS
  const row = Math.floor((frame - 1) / COLUMNS)
  return {
    backgroundImage: `url("${clipSrc(move, occasion)}")`,
    backgroundRepeat: 'no-repeat',
    backgroundSize: `${COLUMNS * 100}% ${rows * 100}%`,
    backgroundPosition: `${(column / (COLUMNS - 1)) * 100}% ${(row / (rows - 1)) * 100}%`,
  }
}
