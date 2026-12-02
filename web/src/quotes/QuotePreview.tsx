import { useEffect, useState } from 'react'
import { Dialog } from '../community/ui'
import type { CoverSource } from '../covers/storage'
import type { QuoteItem } from './allQuotes'
import { pictureFileName, type Sent } from './sendPicture'

export type MakePicture = (item: QuoteItem, source: CoverSource | null, stamp: number) => Promise<Blob>

type Props = {
  item: QuoteItem
  source: CoverSource | null
  /** When the book's cover last changed: a kept photo is only good for that version. */
  stamp: number
  makePicture: MakePicture
  send: (file: File) => Promise<Sent>
  onClose: () => void
}

const failure = (e: unknown) => `Couldn't share: ${e instanceof Error ? e.message : String(e)}`

/**
 * The picture a friend will get, made before Send: the iPhone only opens its share sheet straight from a tap, so nothing
 * may be left to wait for once Send is pressed.
 */
export function QuotePreview({ item, source, stamp, makePicture, send, onClose }: Props) {
  const [picture, setPicture] = useState<{ file: File; url: string } | null>(null)
  const [message, setMessage] = useState('')
  const [making, setMaking] = useState(true)

  useEffect(() => {
    let live = true
    let url: string | null = null
    makePicture(item, source, stamp).then(
      (blob) => {
        if (!live) return
        const file = new File([blob], pictureFileName(item.book.title), { type: 'image/png' })
        url = URL.createObjectURL(file)
        setPicture({ file, url })
        setMaking(false)
      },
      (e: unknown) => {
        if (!live) return
        setMessage(failure(e))
        setMaking(false)
      },
    )
    return () => {
      live = false
      if (url) URL.revokeObjectURL(url)
    }
  }, [item, source, stamp, makePicture])

  const sendIt = () => {
    if (!picture) return
    setMessage('')
    // Called at once, inside the tap.
    send(picture.file).then(
      (sent) => setMessage(sent === 'saved' ? `Saved as ${picture.file.name}` : ''),
      (e: unknown) => setMessage(failure(e)),
    )
  }

  return (
    <Dialog title="Share quote" onClose={onClose}>
      <div className="quote-preview">
        {making && <p className="hint">Making the picture…</p>}
        {picture && <img src={picture.url} alt="The picture" />}
      </div>
      <p className="hint" role="status">{message}</p>
      <div className="dialog__actions">
        <button type="button" className="primary" disabled={!picture} onClick={sendIt}>Send</button>
        <button type="button" onClick={onClose}>Close</button>
      </div>
    </Dialog>
  )
}
