import { useEffect, useState } from 'react'
import { formatCountdown } from './format'

const secondsLeft = (target: Date, now: () => Date) => Math.max(0, Math.floor((target.getTime() - now().getTime()) / 1000))

/** "Next puzzles in" with the time left as a large number, ticking once a second until [target]. */
export function Countdown({ target, now }: { target: Date; now: () => Date }) {
  const [remaining, setRemaining] = useState(() => secondsLeft(target, now))
  useEffect(() => {
    const tick = () => setRemaining(secondsLeft(target, now))
    tick()
    const timer = setInterval(tick, 1000)
    return () => clearInterval(timer)
  }, [target, now])
  return (
    <div className="countdown">
      <p className="soft">Next puzzles in</p>
      <p className="countdown-number">{formatCountdown(remaining)}</p>
    </div>
  )
}
