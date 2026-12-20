/** How long a call to an Edge Function may take before it counts as a network failure. */
export const REQUEST_TIMEOUT_MS = 15_000

export interface FunctionOptions {
  publishableKey: string
  fetch?: typeof fetch
  timeoutMs?: number
}

export interface FunctionReply {
  status: number
  text: string
}

/**
 * POSTs `{action, ...fields}` to one Edge Function with the player's bearer token and the publishable key.
 * After a 401 it asks `token(true)` for a refreshed token and tries once more. A fetch failure or timeout throws
 * [networkError]; any HTTP reply is returned as it is, for the caller's own error mapping.
 */
export function createFunctionClient(
  baseUrl: string,
  name: string,
  token: (forceRefresh?: boolean) => Promise<string>,
  options: FunctionOptions,
  networkError: () => Error,
): (action: string, fields?: Record<string, unknown>) => Promise<FunctionReply> {
  const url = baseUrl.replace(/\/+$/, '') + '/functions/v1/' + name
  const doFetch = options.fetch ?? ((input, init) => fetch(input, init))
  const timeoutMs = options.timeoutMs ?? REQUEST_TIMEOUT_MS

  async function send(body: string, bearer: string): Promise<FunctionReply> {
    const controller = new AbortController()
    const timer = setTimeout(() => controller.abort(), timeoutMs)
    try {
      const response = await doFetch(url, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          apikey: options.publishableKey,
          Authorization: `Bearer ${bearer}`,
        },
        body,
        signal: controller.signal,
      })
      return { status: response.status, text: await response.text() }
    } catch {
      throw networkError()
    } finally {
      clearTimeout(timer)
    }
  }

  return async (action, fields = {}) => {
    const body = JSON.stringify({ action, ...fields })
    let reply = await send(body, await token(false))
    if (reply.status === 401) reply = await send(body, await token(true))
    return reply
  }
}

/** The `error` code of a JSON error body, or null. */
export function errorCode(text: string): string | null {
  try {
    const body: unknown = JSON.parse(text)
    if (typeof body === 'object' && body !== null && typeof (body as { error?: unknown }).error === 'string') {
      return (body as { error: string }).error
    }
  } catch {
    // not JSON: keep the status only
  }
  return null
}
