import { fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'

import '@/providers/i18n'
import { ScheduleEditor } from './ScheduleEditor'
import type { TableScheduleEntry } from '../types'

const BUENOS_AIRES = 'America/Argentina/Buenos_Aires'

/** Wednesday 01:00 UTC is Tuesday 10:00 PM in Buenos Aires — the case where the day itself moves. */
const CROSSES_MIDNIGHT: TableScheduleEntry = { weekday: 'Wednesday', hourtime: '01:00:00', duration: '03:00' }

describe('ScheduleEditor', () => {
  it('shows the slot in the reader zone, and says what is stored underneath', () => {
    render(<ScheduleEditor value={[CROSSES_MIDNIGHT]} onChange={vi.fn()} timeZone={BUENOS_AIRES} />)

    expect(screen.getByText('Martes 10:00 p. m.–1:00 a. m.')).toBeInTheDocument()
    expect(screen.getByText('En UTC: Miércoles 1:00 a. m.')).toBeInTheDocument()
  })

  it('adds nothing on its own: slots come from the grid now', () => {
    render(<ScheduleEditor value={[]} onChange={vi.fn()} timeZone={BUENOS_AIRES} />)

    // No day picker, no hour field, no "add" button — one way to add a slot, and it is not here.
    expect(screen.queryByRole('button', { name: 'Agregar' })).not.toBeInTheDocument()
    expect(screen.getByText(/cuadrícula/i)).toBeInTheDocument()
  })

  it('changes the length of one slot without touching the others', async () => {
    const onChange = vi.fn()
    const saturday: TableScheduleEntry = { weekday: 'Saturday', hourtime: '18:00:00', duration: '03:00' }
    render(<ScheduleEditor value={[CROSSES_MIDNIGHT, saturday]} onChange={onChange} timeZone={BUENOS_AIRES} />)

    fireEvent.change(screen.getByLabelText('Duración de Sábado 3:00 p. m.'), { target: { value: '06:00' } })

    expect(onChange).toHaveBeenCalledWith([CROSSES_MIDNIGHT, { ...saturday, duration: '06:00' }])
  })

  it('takes a length that is not a round number of hours', () => {
    const onChange = vi.fn()
    render(<ScheduleEditor value={[CROSSES_MIDNIGHT]} onChange={onChange} timeZone={BUENOS_AIRES} />)

    // 45 minutes and 2 h 45 are real sessions; a list of round numbers could not hold either.
    fireEvent.change(screen.getByLabelText('Duración de Martes 10:00 p. m.'), { target: { value: '00:45' } })

    expect(onChange).toHaveBeenCalledWith([{ ...CROSSES_MIDNIGHT, duration: '00:45' }])
  })

  it('removes the slot the person asked to remove', async () => {
    const user = userEvent.setup()
    const onChange = vi.fn()
    const saturday: TableScheduleEntry = { weekday: 'Saturday', hourtime: '18:00:00', duration: '03:00' }
    render(<ScheduleEditor value={[CROSSES_MIDNIGHT, saturday]} onChange={onChange} timeZone={BUENOS_AIRES} />)

    await user.click(screen.getByRole('button', { name: 'Quitar Martes 10:00 p. m.' }))

    expect(onChange).toHaveBeenCalledWith([saturday])
  })
})
