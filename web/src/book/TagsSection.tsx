import { useEffect, useRef, useState } from 'react'
import { TagInput } from './TagInput'

type Props = {
  tags: string[]
  /** Tags already used in the library, offered as you type. */
  suggestions: string[]
  onChange: (tags: string[]) => void
}

/** The book's tags to read; "Add a tag" opens the box that adds and removes them, until Done. */
export function TagsSection({ tags, suggestions, onChange }: Props) {
  const [open, setOpen] = useState(false)
  const section = useRef<HTMLElement>(null)
  const link = useRef<HTMLButtonElement>(null)
  const opened = useRef(false)
  useEffect(() => {
    if (open) section.current?.querySelector('input')?.focus()
    else if (opened.current) link.current?.focus()
    opened.current = open
  }, [open])
  return (
    <section ref={section} className="book-section" aria-labelledby="tags-title">
      <h2 id="tags-title">Tags</h2>
      {open ? (
        <div className="tags-edit">
          <TagInput label="Tags" bare tags={tags} suggestions={suggestions} onChange={onChange} />
          <button type="button" className="club-link" onClick={() => setOpen(false)}>Done</button>
        </div>
      ) : (
        <div className="tags-shown">
          {tags.length > 0 && (
            <ul>
              {[...new Set(tags)].map((t) => <li key={t} className="tag-chip">{t}</li>)}
            </ul>
          )}
          <button ref={link} type="button" className="club-link" onClick={() => setOpen(true)}>Add a tag</button>
        </div>
      )}
    </section>
  )
}
