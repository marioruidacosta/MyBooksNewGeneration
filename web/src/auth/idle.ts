/**
 * Each device keeps its own session, for as long as it is used: after [IDLE_LIMIT_MS] without use it asks for a new
 * sign-in. (A job on the server also ends sessions that stopped refreshing, for devices that never come back.)
 */
export const IDLE_LIMIT_MS = 90 * 24 * 60 * 60 * 1000

/** When this device last used the app. */
export const LAST_USED_KEY = 'mybooks.auth.lastUsed'
/** Set when the session ended for lack of use, so that the sign-in page can say why. */
export const EXPIRED_KEY = 'mybooks.auth.expired'

/** Coming back after this long without use, home asks about the book that was being read. */
export const AWAY_MS = 14 * 24 * 60 * 60 * 1000
/** Set when this device was used again after [AWAY_MS], until home's question is answered. */
const AWAY_KEY = 'mybooks.auth.away'
const awayListeners = new Set<() => void>()

/** Called whenever [isAway] changes. Returns the way to stop. */
export function onAway(listener: () => void): () => void {
  awayListeners.add(listener)
  return () => awayListeners.delete(listener)
}

export function isAway(): boolean {
  try {
    return window.localStorage.getItem(AWAY_KEY) === '1'
  } catch {
    return false
  }
}

/** Home's question was answered, or there was nothing to ask. */
export function answered(): void {
  try {
    window.localStorage.removeItem(AWAY_KEY)
  } catch {
    // Nothing kept.
  }
  awayListeners.forEach((l) => l())
}

export function markUsed(now: number = Date.now()): void {
  try {
    const last = Number(window.localStorage.getItem(LAST_USED_KEY))
    window.localStorage.setItem(LAST_USED_KEY, String(now))
    if (last > 0 && now - last >= AWAY_MS) {
      window.localStorage.setItem(AWAY_KEY, '1')
      awayListeners.forEach((l) => l())
    }
  } catch {
    // No storage: the session then has no limit on this device, and the server's job still ends it.
  }
}

/** Never true without a recorded use (a session from before this version starts counting now) or with a clock moved back. */
export function isIdle(now: number = Date.now()): boolean {
  try {
    const last = Number(window.localStorage.getItem(LAST_USED_KEY))
    return Number.isFinite(last) && last > 0 && last <= now && now - last > IDLE_LIMIT_MS
  } catch {
    return false
  }
}

export function noteExpired(): void {
  try {
    window.localStorage.setItem(EXPIRED_KEY, '1')
  } catch {
    // The sign-in page just won't say why.
  }
}

export function wasExpired(): boolean {
  try {
    return window.localStorage.getItem(EXPIRED_KEY) === '1'
  } catch {
    return false
  }
}

export function clearExpired(): void {
  try {
    window.localStorage.removeItem(EXPIRED_KEY)
  } catch {
    // Nothing kept.
  }
}
