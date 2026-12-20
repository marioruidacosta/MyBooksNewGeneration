import { fireEvent, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { GameError } from '../../api/play'
import type { PlayApi } from '../../api/play'
import { fullDay } from '../../test-fakes'
import { renderAt } from '../../test-render'

const DATE = '2026-12-14'

const renderRoute = (play: PlayApi, kind: string) =>
  renderAt(`/play/${DATE}/${kind}`, { play: { ...play, today: play.today ?? (() => Promise.resolve(fullDay(DATE))) } as PlayApi })

describe('PuzzleRoute', () => {
  it('directUrlToAPuzzleRenders', async () => {
    // A reload or a shared link lands straight on the puzzle: Libravio is already signed in.
    renderRoute({ day: () => Promise.resolve(fullDay(DATE)) } as unknown as PlayApi, 'glyph')
    expect(await screen.findByRole('heading', { name: 'Glyph' })).toBeInTheDocument()
  })

  it('shows Try again on a load error and loads again', async () => {
    const day = vi.fn().mockRejectedValueOnce(new GameError('NETWORK')).mockResolvedValue(fullDay(DATE))
    renderRoute({ day } as unknown as PlayApi, 'secret_rule')
    fireEvent.click(await screen.findByRole('button', { name: 'Try again' }))
    expect(await screen.findByRole('heading', { name: 'Secret Rule' })).toBeInTheDocument()
  })

  it('sends an unknown kind to Today', async () => {
    renderRoute({ day: () => Promise.resolve(fullDay(DATE)) } as unknown as PlayApi, 'nonsense')
    expect(await screen.findByRole('heading', { level: 1, name: 'Brainshelf' })).toBeInTheDocument()
  })

  it('says so when the day has no puzzle of that kind', async () => {
    const day = { date: DATE, puzzles: fullDay(DATE).puzzles.filter((p) => p.kind !== 'bridge') }
    renderRoute({ day: () => Promise.resolve(day) } as unknown as PlayApi, 'bridge')
    expect(await screen.findByRole('button', { name: 'Try again' })).toBeInTheDocument()
  })
})
