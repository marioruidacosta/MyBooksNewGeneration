import { useEffect, useState } from 'react'
import { Dialog } from '../community/ui'
import type { CoverSource } from '../covers/storage'
import { problemText } from '../ui/problemText'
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

const failure = (e: unknown) => problemText(e, "Couldn't share the picture. Try again.")

/**
 * The picture a friend will get, made before Send: the iPhone only opens its share sheet straight from a tap, so nothing
 * may be left to wait for once Send is pressed.
 */
export function QuotePreview({ item, source, stamp, makePicture, send, onClose }: Props) {
  const [picture, setPicture] = useState<{ file: File; url: string } | null>(null)
  const [message, setMessage] = useState('')
  const [making, setMaking] = useState(true)
  const [sending, setSending] = useState(false)

  useEffect(() => {
    let live = true
    let url: string | null = null
    setPicture(null)
    setMaking(true)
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
    if (!picture || sending) return
    setMessage('')
    setSending(true)
    // Called at once, inside the tap.
    send(picture.file)
      .then(
        (sent) => setMessage(sent === 'saved' ? `Saved as ${picture.file.name}` : ''),
        (e: unknown) => setMessage(failure(e)),
      )
      .finally(() => setSending(false))
  }
  // What the picture says, for a screen reader.
  const words = [...item.quote.text]
  const described = words.length > 200 ? `${words.slice(0, 200).join('')}…` : item.quote.text

  return (
    <Dialog title="Share quote" onClose={onClose}>
      <div className="quote-preview">{picture && <img src={picture.url} alt={described} />}</div>
      <p className="hint" role="status">{making ? 'Making the picture…' : message}</p>
      <div className="dialog__actions">
        <button type="button" className="primary" disabled={!picture || sending} onClick={sendIt}>Send</button>
        <button type="button" onClick={onClose}>Close</button>
      </div>
    </Dialog>
  )
}
