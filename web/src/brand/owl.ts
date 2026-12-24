import type { Occasion } from './occasion'

/** The owl's face, as in the app's icon; or the reading owl with its open book, the mascot. */
export type OwlKind = 'face' | 'reading'

/** The address of the owl's picture (public/owl, drawn by scripts/draw-owl.py): dressed for [occasion], or plain. */
export const owlSrc = (kind: OwlKind, occasion?: Occasion): string =>
  `${import.meta.env.BASE_URL}owl/${kind}${occasion ? `-${occasion}` : ''}.webp`
