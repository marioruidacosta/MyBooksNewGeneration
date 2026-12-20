import { useContext, useMemo } from 'react'
import { Link, Outlet } from '@tanstack/react-router'
import { supabase } from '../supabase'
import { SUPABASE_URL } from '../supabase-config'
import { BrainshelfContext, createBrainshelfServices, type BrainshelfServices } from './services'
import { prefersReducedMotion } from '../ui/motion'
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
  return (
    <BrainshelfContext.Provider value={services}>
      <div className={motion ? 'brainshelf bs-arcade bs-motion' : 'brainshelf bs-arcade'}>
        <nav className="bs-nav" aria-label="Brainshelf">
          <Link to="/brainshelf" activeOptions={{ exact: true }}>Today</Link>
          <Link to="/brainshelf/board">Board</Link>
          <Link to="/brainshelf/about">About</Link>
        </nav>
        <Outlet />
      </div>
    </BrainshelfContext.Provider>
  )
}
