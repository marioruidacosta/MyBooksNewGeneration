import { GameError } from '../api/play'

/** Maps anything a load can throw to a GameError, like `toGameError` in TodayViewModel.kt. */
export function toGameError(e: unknown): GameError {
  if (e instanceof GameError) return e
  return new GameError('UNKNOWN', 0, null)
}

/** The sentence for an error; same copy as the Android `error_*` strings. */
export function errorMessage(error: GameError): string {
  switch (error.code) {
    case 'NETWORK':
      return 'No connection. Check your network and try again.'
    case 'NOT_GENERATED':
      return "Today's puzzles are not ready yet. Try again in a minute."
    case 'AUTH_UNAVAILABLE':
      return 'Could not sign you in right now. Try again in a moment.'
    case 'UNAUTHORIZED':
      return 'Your session expired. Try again.'
    case 'FUTURE_DAY':
      return 'That day has not started yet.'
    case 'FINISHED':
      return 'This puzzle is already finished.'
    case 'CONFLICT':
      return 'Something changed while you played. Try again.'
    default:
      return 'Something went wrong. Try again.'
  }
}
