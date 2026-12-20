import type { Kind } from '../core/kinds'

interface KindStyle {
  title: string
  hint: string
  /** CSS variable names from theme.css, so light and dark follow the page. */
  accent: string
  container: string
  /** Material icon path on a 24 x 24 canvas. */
  icon: string
}

export const KIND_STYLE: Record<Kind, KindStyle> = {
  secret_rule: {
    title: 'Secret Rule', hint: 'Find the hidden rule', accent: 'var(--rule-accent)', container: 'var(--rule-container)',
    icon: 'M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z',
  },
  glyph: {
    title: 'Glyph', hint: 'Decode the alien writing', accent: 'var(--glyph-accent)', container: 'var(--glyph-container)',
    icon: 'M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 0 0 0-1.41l-2.34-2.34a1 1 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z',
  },
  bridge: {
    title: 'Bridge', hint: 'Connect two words through related ones', accent: 'var(--bridge-accent)', container: 'var(--bridge-container)',
    icon: 'M12 4l-1.41 1.41L16.17 11H4v2h12.17l-5.58 5.59L12 20l8-8z',
  },
  first_line: {
    title: 'First Line', hint: 'Name the book from its opening line', accent: 'var(--first-line-accent)', container: 'var(--first-line-container)',
    icon: 'M6 17h3l2-4V7H5v6h3zm8 0h3l2-4V7h-6v6h3z',
  },
  shelf_order: {
    title: 'Shelf Order', hint: 'Put five books in the order they were first published', accent: 'var(--shelf-accent)', container: 'var(--shelf-container)',
    icon: 'M3 13h2v-2H3v2zm0 4h2v-2H3v2zm0-8h2V7H3v2zm4 4h14v-2H7v2zm0 4h14v-2H7v2zM7 7v2h14V7H7z',
  },
}
