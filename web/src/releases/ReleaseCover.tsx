import { useState } from 'react'
import { GeneratedCover } from '../covers/generated'

/** A new book's cover, loaded as it comes into view and without telling its host the page; the title cover without one. */
export function ReleaseCover({ book, className = '' }: { book: { title: string; authors: string[]; cover: string | null }; className?: string }) {
  const [broken, setBroken] = useState<string | null>(null)
  if (book.cover === null || broken === book.cover) {
    return <GeneratedCover title={book.title} authors={book.authors.join(', ')} className={`release__cover ${className}`.trim()} />
  }
  return (
    <img
      className={`release__cover ${className}`.trim()}
      src={book.cover}
      alt={`Cover of ${book.title}`}
      loading="lazy"
      referrerPolicy="no-referrer"
      onError={() => setBroken(book.cover)}
    />
  )
}
