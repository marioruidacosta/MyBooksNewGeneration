import { useContext, useMemo } from 'react'
import { Link, Outlet } from '@tanstack/react-router'
import { supabase } from '../supabase'
import { SUPABASE_URL } from '../supabase-config'
import { BrainshelfContext, createBrainshelfServices, type BrainshelfServices } from './services'
import { prefersReducedMotion } from '../ui/motion'
import { useBrainshelfLook } from '../useBrainshelfLook'
import { BrainshelfLookSwitch } from '../BrainshelfLookSwitch'
import './brainshelf.css'
import './arcade/arcade.css'

let production: BrainshelfServices | null = null

/** The section: its tabs above the page. Uses the services given above it (tests), else the real ones. */
export function BrainshelfLayout() {
  const given = useContext(BrainshelfContext)
  const services = useMemo(
    () => given ?? (production ??= createBrainshelfServices(supabase, SUPABASE_URL, import.meta.env.VITE_SUPABASE_ANON_KEY || 'missing-anon-key')),
    [given],
  )
  // Read once per mount: the arcade's motion classes only animate under .bs-motion.
  const motion = useMemo(() => !prefersReducedMotion(), [])
  // The look changes in place, so an open game keeps its state.
  const look = useBrainshelfLook() === 'theme' ? 'bs-themed' : 'bs-arcade'
  return (
    <BrainshelfContext.Provider value={services}>
      <div className={`brainshelf bs-look ${look}${motion ? ' bs-motion' : ''}`}>
        <nav className="bs-nav" aria-label="Brainshelf">
          <Link to="/brainshelf" activeOptions={{ exact: true }}>Today</Link>
          <Link to="/brainshelf/board">Board</Link>
          <Link to="/brainshelf/about">About</Link>
          {/* On a computer only (CSS): the top bar has no room; the phone has it next to Theme in More. */}
          <BrainshelfLookSwitch className="look-switch bs-look-switch" />
        </nav>
        <Outlet />
      </div>
    </BrainshelfContext.Provider>
  )
}
