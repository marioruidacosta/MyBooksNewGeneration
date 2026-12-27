import { SUPABASE_URL } from '../supabase-config'

/** Where shared cover photos are kept: `shared-covers/<owner>/<shared id>.jpg`, as the community gets them. */
export const SHARED_COVERS = 'shared-covers'

/**
 * The link to show for a community book's cover: a shared cover photo comes as its path in this server's public
 * bucket (as avatars do), any other cover as its link.
 */
export function coverLink(url: string | null, server: string = SUPABASE_URL): string | null {
  if (url !== null && url.startsWith(`${SHARED_COVERS}/`)) return `${server}/storage/v1/object/public/${url}`
  return url
}

/** The reverse, for a cover sent to the server: it takes this server's shared photos only as their path. */
export function coverToSend(url: string | null, server: string = SUPABASE_URL): string | null {
  const start = coverLink(`${SHARED_COVERS}/`, server)!
  return url !== null && url.startsWith(start) ? `${SHARED_COVERS}/${url.slice(start.length)}` : url
}
