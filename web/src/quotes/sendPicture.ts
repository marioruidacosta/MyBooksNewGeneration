/** What became of a picture sent: shared (the share sheet), cancelled there, or saved as a download. */
export type Sent = 'shared' | 'cancelled' | 'saved'

type Sharing = Partial<Pick<Navigator, 'share' | 'canShare'>>

/** The picture's file name: the title, without what a file name can't hold, at most 60 letters. */
export function pictureFileName(title: string): string {
  const safe = [...title.replace(/[\\/:*?"<>|]+/g, '').trim()].slice(0, 60).join('').trim()
  return `${safe || 'quote'}-quote.png`
}

/**
 * To the share sheet where there is one (the iPhone), else a download. The share is asked for before anything is
 * awaited: Safari only opens it straight from the tap.
 */
export async function sendPicture(file: File, nav: Sharing = navigator): Promise<Sent> {
  if (nav.share && nav.canShare?.({ files: [file] })) {
    const shared = nav.share({ files: [file] })
    try {
      await shared
      return 'shared'
    } catch (e) {
      if (e instanceof DOMException && e.name === 'AbortError') return 'cancelled'
      throw e
    }
  }
  const url = URL.createObjectURL(file)
  const link = document.createElement('a')
  link.href = url
  link.download = file.name
  link.click()
  setTimeout(() => URL.revokeObjectURL(url), 60_000)
  return 'saved'
}
