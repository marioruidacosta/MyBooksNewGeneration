import type { Kind } from '../core/kinds'

interface KindStyle {
  title: string
  hint: string
  /** The game's arcade colour (icons, borders, buttons). The palette is always dark, whatever the Libravio theme. */
  accent: string
  /** A deep shade of the accent: the top of the game's background glow. */
  deep: string
  /** A soft tint of the accent for panels on the dark background. */
  container: string
  /** Emoji for one life (a try, a test, a guess); purely decorative. */
  life: string
  /** Material icon path on a 24 x 24 canvas. */
  icon: string
}

export const KIND_STYLE: Record<Kind, KindStyle> = {
  secret_rule: {
    title: 'Secret Rule', hint: 'Find the hidden rule', accent: '#1fb59a', deep: '#0f5e52', container: 'rgb(31 181 154 / 0.18)', life: '🧪',
    icon: 'M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z',
  },
  glyph: {
    title: 'Glyph', hint: 'Decode the alien writing', accent: '#9b5de5', deep: '#4b2580', container: 'rgb(155 93 229 / 0.2)', life: '❤️',
    icon: 'M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 0 0 0-1.41l-2.34-2.34a1 1 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z',
  },
  bridge: {
    title: 'Bridge', hint: 'Connect two words through related ones', accent: '#ff9f1c', deep: '#7a3410', container: 'rgb(255 159 28 / 0.18)', life: '🔗',
    icon: 'M12 4l-1.41 1.41L16.17 11H4v2h12.17l-5.58 5.59L12 20l8-8z',
  },
  first_line: {
    title: 'First Line', hint: 'Name the book from its opening line', accent: '#4f8cff', deep: '#1b3a8a', container: 'rgb(79 140 255 / 0.2)', life: '📖',
    icon: 'M6 17h3l2-4V7H5v6h3zm8 0h3l2-4V7h-6v6h3z',
  },
  shelf_order: {
    title: 'Shelf Order', hint: 'Put five books in the order they were first published', accent: '#43aa8b', deep: '#12553f', container: 'rgb(67 170 139 / 0.2)', life: '📚',
    icon: 'M3 13h2v-2H3v2zm0 4h2v-2H3v2zm0-8h2V7H3v2zm4 4h14v-2H7v2zm0 4h14v-2H7v2zM7 7v2h14V7H7z',
  },
  books_quiz: {
    title: 'Books Quiz', hint: 'Five quick questions about books, 20 seconds each', accent: '#f15bb5', deep: '#7a1650', container: 'rgb(241 91 181 / 0.18)', life: '❓',
    icon: 'M11 18h2v-2h-2v2zm1-16C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.41 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8zm0-14c-2.21 0-4 1.79-4 4h2c0-1.1.9-2 2-2s2 .9 2 2c0 2-3 1.75-3 5h2c0-2.25 3-2.5 3-5 0-2.21-1.79-4-4-4z',
  },
}
