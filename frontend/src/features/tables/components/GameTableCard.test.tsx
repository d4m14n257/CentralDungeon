import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { MemoryRouter } from 'react-router'

import '@/providers/i18n'
import { GameTableCard } from './GameTableCard'
import type { GameTableSummary } from '../types'

const baseTable: GameTableSummary = {
  id: 'table-1',
  name: 'Curse of Strahd',
  status: 'Opened',
  tableTypeName: 'Public',
  tableTypeCode: 'PUBLIC',
  maxPlayers: 4,
  playerCount: 2,
  schedule: [],
  scheduleConflict: false,
  applied: false,
  joined: false,
  seekingPlayers: false,
  primaryMaster: { userId: 'master-1', name: 'BrowserTester', masterType: 'Primary' },
}

function renderCard(table: GameTableSummary, options: { linkTo?: string } = {}) {
  return render(
    <MemoryRouter>
      <GameTableCard table={table} {...options} />
    </MemoryRouter>,
  )
}

describe('GameTableCard', () => {
  it('translates the type the application shipped, and does not show its English label', () => {
    renderCard(baseTable)

    expect(screen.getByText('Pública')).toBeInTheDocument()
    expect(screen.queryByText('Public')).not.toBeInTheDocument()
  })

  it('shows verbatim the type a person named, because that one has no code', () => {
    renderCard({ ...baseTable, tableTypeCode: null, tableTypeName: 'Mesa de campaña larga' })

    expect(screen.getByText('Mesa de campaña larga')).toBeInTheDocument()
  })

  it('links to the default player detail route when linkTo is not given', () => {
    renderCard(baseTable)

    expect(screen.getByRole('link')).toHaveAttribute('href', '/player/tables/table-1')
  })

  it('links to the given route when linkTo is passed (master detail route)', () => {
    renderCard(baseTable, { linkTo: '/master/tables/table-1' })

    expect(screen.getByRole('link')).toHaveAttribute('href', '/master/tables/table-1')
  })

  it('shows the capped player count when maxPlayers is set', () => {
    renderCard(baseTable)

    expect(screen.getByText('2 / 4 jugadores')).toBeInTheDocument()
  })

  it('shows the unlimited player count when maxPlayers is null', () => {
    renderCard({ ...baseTable, maxPlayers: null })

    expect(screen.getByText('2 jugadores')).toBeInTheDocument()
  })

  it('omits the table type line when tableTypeName is null', () => {
    renderCard({ ...baseTable, tableTypeName: null })

    expect(screen.queryByText('Public')).not.toBeInTheDocument()
  })

  it('shows the already-applied chip when the server marks the table as applied', () => {
    renderCard({ ...baseTable, applied: true })

    expect(screen.getByText('Ya te postulaste')).toBeInTheDocument()
  })

  /** An accepted player is no longer an applicant: the chip says they play there. */
  it('says the reader plays at the table, not that they applied, once accepted', () => {
    renderCard({ ...baseTable, applied: true, joined: true })

    expect(screen.getByText('Ya eres jugador')).toBeInTheDocument()
    expect(screen.queryByText('Ya te postulaste')).not.toBeInTheDocument()
  })

  it('omits the already-applied chip by default', () => {
    renderCard(baseTable)

    expect(screen.queryByText('Ya te postulaste')).not.toBeInTheDocument()
  })

  /**
   * The agenda travels in UTC and is shown in local time: Wednesday 01:00 UTC is Tuesday 10:00 PM
   * in the zone the suite runs in (`vite.config.ts`), so the day shifts one back.
   */
  it('shows the agenda converted to the reader zone, not the UTC it travels in', () => {
    renderCard({ ...baseTable, schedule: [{ weekday: 'Wednesday', hourtime: '01:00:00', duration: '03:00' }] })

    // One zone name closes the whole agenda, so a list of slots is not repeated with it.
    expect(screen.getByText(/Martes 10:00\s+p\.\s+m\.–1:00\s+a\.\s+m\.\s+GMT-3/)).toBeInTheDocument()
  })

  /** The warning shows on the card, not only when somebody tries to apply. */
  it('warns when the table clashes with something the reader is already in', () => {
    renderCard({ ...baseTable, scheduleConflict: true })

    expect(screen.getByText('Choca con una mesa tuya')).toBeInTheDocument()
  })

  it('does not warn when there is no clash', () => {
    renderCard(baseTable)

    expect(screen.queryByText('Choca con una mesa tuya')).not.toBeInTheDocument()
  })

  it('marks a running table that is looking for players, and nothing else', () => {
    const { unmount } = renderCard({ ...baseTable, status: 'InProgress', seekingPlayers: true })
    expect(screen.getByText('Busca jugadores')).toBeInTheDocument()
    unmount()

    renderCard({ ...baseTable, status: 'InProgress', seekingPlayers: false })
    expect(screen.queryByText('Busca jugadores')).not.toBeInTheDocument()
  })
})
