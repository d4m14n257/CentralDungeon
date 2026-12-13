import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import '@/providers/i18n'
import type { GameTableStatus } from '@/features/tables'
import { MasterTableStatusNotice } from './MasterTableStatusNotice'

const requestPause = vi.fn()
const requestFinish = vi.fn()
const requestCancel = vi.fn()
const cancelNow = vi.fn()
const setSeeking = vi.fn()

vi.mock('react-router', async () => {
  const actual = await vi.importActual<typeof import('react-router')>('react-router')
  return { ...actual, useNavigate: () => vi.fn() }
})

vi.mock('sonner', () => ({ toast: { success: vi.fn(), error: vi.fn() } }))

/**
 * The lifecycle mutations are stubbed; the real `JustifiedTableActionDialog` is not.
 *
 * What is being tested is the screen's own decision — which act is offered in which status, and what
 * the justification travels as — and the dialog is where that justification is written.
 */
vi.mock('@/features/tables', async () => {
  const actual = await vi.importActual<typeof import('@/features/tables')>('@/features/tables')
  const idle = () => ({ mutate: vi.fn(), isPending: false })
  return {
    JustifiedTableActionDialog: actual.JustifiedTableActionDialog,
    // The real one: it is a pure mapping from an error to a key, and stubbing it would test the stub.
    pauseRequestErrorKey: actual.pauseRequestErrorKey,
    useCancelTable: () => ({ mutate: cancelNow, isPending: false }),
    useDeleteTable: idle,
    useResubmitTable: idle,
    useStartTable: idle,
    useSubmitTableForReview: idle,
    useSetSeekingPlayers: () => ({ mutate: setSeeking, isPending: false }),
    useRequestTablePause: () => ({ mutate: requestPause, isPending: false }),
    useRequestTableFinish: () => ({ mutate: requestFinish, isPending: false }),
    useRequestTableCancel: () => ({ mutate: requestCancel, isPending: false }),
  }
})

const confirm = vi.fn()
vi.mock('@/hooks/useConfirm', () => ({ useConfirm: () => confirm, useConfirmOpen: () => false }))

function renderNotice(
  status: GameTableStatus,
  isPrimary = true,
  seats: { seekingPlayers?: boolean; maxPlayers?: number | null; playerCount?: number } = {},
) {
  render(
    <MemoryRouter>
      <MasterTableStatusNotice
        tableId="table-1"
        status={status}
        isPrimary={isPrimary}
        seekingPlayers={seats.seekingPlayers ?? false}
        maxPlayers={seats.maxPlayers ?? 5}
        playerCount={seats.playerCount ?? 2}
      />
    </MemoryRouter>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  confirm.mockResolvedValue(true)
})

describe('MasterTableStatusNotice · requesting a pause', () => {
  /** There is nothing to pause before the table is running, so the act is absent. */
  it('offers the pause request only on a table that is running', () => {
    const { unmount } = render(<span />)
    unmount()

    renderNotice('InProgress')
    expect(screen.getByRole('button', { name: 'Pedir pausa' })).toBeInTheDocument()
  })

  it('offers nothing to ask on a table that has not started', () => {
    renderNotice('Opened')

    expect(screen.queryByRole('button', { name: 'Pedir pausa' })).not.toBeInTheDocument()
  })

  /**
   * **The button is gone and a sentence replaces it** once the request is in.
   *
   * The sentence matters as much as the absence: `PauseRequested` reads like a pause, and a master
   * who takes it for one stops turning up while the calendar is still promising dates to their
   * players. Only an admin's answer freezes the agenda.
   */
  it('replaces the button with the wait once a pause has been asked for', () => {
    renderNotice('PauseRequested')

    expect(screen.queryByRole('button', { name: 'Pedir pausa' })).not.toBeInTheDocument()
    expect(screen.getByText(/todavía no te respondieron/)).toBeInTheDocument()
    expect(screen.getByText(/la mesa sigue en curso/)).toBeInTheDocument()
  })

  /**
   * Asking for a pause is taken from **any** master of the table, unlike everything in
   * the other transitions: a co-master running the sessions is exactly the person who knows it has to stop.
   */
  it('lets a co-master ask, while the Primary-only transitions stay hidden from them', () => {
    renderNotice('InProgress', false)

    expect(screen.getByRole('button', { name: 'Pedir pausa' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Pedir finalizar mesa' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Pedir cancelar mesa' })).not.toBeInTheDocument()
  })

  /** A pause asks for a reason, and it is what the admin reads to decide. */
  it('sends the reason that was written', async () => {
    const user = userEvent.setup()
    renderNotice('InProgress')

    await user.click(screen.getByRole('button', { name: 'Pedir pausa' }))
    const dialog = within(await screen.findByRole('dialog'))
    await user.type(dialog.getByRole('textbox'), 'Me operan la semana que viene')
    await user.click(dialog.getByRole('button', { name: 'Pedir pausa' }))

    await waitFor(() => expect(requestPause).toHaveBeenCalledWith({ justification: 'Me operan la semana que viene' }, expect.anything()))
  })

  /** A pause already waits on an answer, and the table cannot be asked to close until it is given. */
  it('offers no way to end the table while a pause is waiting on an answer', () => {
    renderNotice('PauseRequested')

    expect(screen.queryByRole('button', { name: 'Pedir cancelar mesa' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Cancelar mesa' })).not.toBeInTheDocument()
  })

  /**
   * The notice says where the table stands in every status, and cancelling sits apart at the
   * right when there are other decisions to keep it away from.
   */
  it('names the situation and keeps cancelling apart from the other decisions', () => {
    renderNotice('InProgress')

    expect(screen.getByText('Se está jugando')).toBeInTheDocument()
    const cancel = screen.getByRole('button', { name: 'Pedir cancelar mesa' })
    expect(cancel.parentElement).toHaveClass('ml-auto')
    expect(screen.getByRole('button', { name: 'Pedir finalizar mesa' }).parentElement).not.toHaveClass('ml-auto')
  })

  /** A status with nothing to decide still has its notice, so the reader learns where to look. */
  it('still says where a finished table stands, with no buttons', () => {
    renderNotice('Finished')

    expect(screen.getByText('Se jugó hasta el final')).toBeInTheDocument()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })

  /** An empty reason never leaves the screen: the schema refuses it before the round trip does. */
  it('refuses to send a pause request with no reason', async () => {
    const user = userEvent.setup()
    renderNotice('InProgress')

    await user.click(screen.getByRole('button', { name: 'Pedir pausa' }))
    const dialog = within(await screen.findByRole('dialog'))
    await user.click(dialog.getByRole('button', { name: 'Pedir pausa' }))

    await waitFor(() => expect(requestPause).not.toHaveBeenCalled())
  })
})

describe('MasterTableStatusNotice · finishing and cancelling go through an admin', () => {
  /** The Primary no longer finishes a running table: it is asked for, with the reason an admin reads. */
  it('turns finishing a running table into a request with a required reason', async () => {
    const user = userEvent.setup()
    renderNotice('InProgress')

    expect(screen.queryByRole('button', { name: 'Finalizar mesa' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Pedir finalizar mesa' }))
    const dialog = within(await screen.findByRole('dialog'))
    await user.click(dialog.getByRole('button', { name: 'Pedir finalizar mesa' }))
    expect(requestFinish).not.toHaveBeenCalled()

    await user.type(dialog.getByRole('textbox'), 'Jugamos la última sesión')
    await user.click(dialog.getByRole('button', { name: 'Pedir finalizar mesa' }))
    await waitFor(() => expect(requestFinish).toHaveBeenCalledWith({ justification: 'Jugamos la última sesión' }, expect.anything()))
  })

  /** A public table is cancelled by asking: the direct button is gone from Opened, running and paused tables. */
  it.each(['Opened', 'InProgress', 'Pause'] as const)('turns cancelling a %s table into a request', async (status) => {
    const user = userEvent.setup()
    renderNotice(status)

    expect(screen.queryByRole('button', { name: 'Cancelar mesa' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Pedir cancelar mesa' }))
    const dialog = within(await screen.findByRole('dialog'))
    await user.type(dialog.getByRole('textbox'), 'No hay quórum')
    await user.click(dialog.getByRole('button', { name: 'Pedir cancelar mesa' }))

    await waitFor(() => expect(requestCancel).toHaveBeenCalledWith({ justification: 'No hay quórum' }, expect.anything()))
    expect(cancelNow).not.toHaveBeenCalled()
  })

  /** A table nobody has seen yet is still cancelled outright, as before. */
  it.each(['Preparation', 'ChangesRequested'] as const)('keeps the direct cancel for a %s table', async (status) => {
    const user = userEvent.setup()
    renderNotice(status)

    expect(screen.queryByRole('button', { name: 'Pedir cancelar mesa' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Cancelar mesa' }))
    const dialog = within(await screen.findByRole('dialog'))
    await user.type(dialog.getByRole('textbox'), 'Ya no la voy a dirigir')
    await user.click(dialog.getByRole('button', { name: 'Cancelar mesa' }))

    await waitFor(() => expect(cancelNow).toHaveBeenCalledWith({ justification: 'Ya no la voy a dirigir' }, expect.anything()))
  })

  /** Only the Primary asks: a co-master sees neither request on a public table. */
  it('hides both requests from a co-master', () => {
    renderNotice('Opened', false)

    expect(screen.queryByRole('button', { name: 'Pedir cancelar mesa' })).not.toBeInTheDocument()
  })

  /** **Asking is not doing**: the notice says the table carries on and offers nothing to press. */
  it.each([
    ['FinishRequested', /Ya pediste que se finalice la mesa y todavía no te respondieron/],
    ['CancelRequested', /Ya pediste que se cancele la mesa y todavía no te respondieron/],
  ] as const)('replaces every act with the wait while %s', (status, sentence) => {
    renderNotice(status)

    expect(screen.getByText(sentence)).toBeInTheDocument()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })
})

describe('MasterTableStatusNotice · looking for players', () => {
  it('offers the search on a running table to any master, and only there', () => {
    renderNotice('InProgress', false)
    expect(screen.getByRole('button', { name: 'Buscar jugadores' })).toBeInTheDocument()
  })

  it('does not offer it before the table runs', () => {
    renderNotice('Opened')
    expect(screen.queryByRole('button', { name: 'Buscar jugadores' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Dejar de buscar' })).not.toBeInTheDocument()
  })

  it('turns the search on, after confirming it', async () => {
    renderNotice('InProgress')
    await userEvent.setup().click(screen.getByRole('button', { name: 'Buscar jugadores' }))
    expect(confirm).toHaveBeenCalledWith(expect.objectContaining({ title: '¿Buscar jugadores para la mesa?' }))
    await waitFor(() => expect(setSeeking).toHaveBeenCalledWith(true, expect.anything()))
  })

  it('turns it off while it is on, after confirming it, and says what it does', async () => {
    renderNotice('InProgress', true, { seekingPlayers: true })
    expect(screen.getByText(/acepta postulaciones hasta completar el cupo/)).toBeInTheDocument()
    await userEvent.setup().click(screen.getByRole('button', { name: 'Dejar de buscar' }))
    expect(confirm).toHaveBeenCalledWith(expect.objectContaining({ title: '¿Dejar de buscar jugadores?' }))
    await waitFor(() => expect(setSeeking).toHaveBeenCalledWith(false, expect.anything()))
  })

  it('does not touch the search when the confirmation is cancelled', async () => {
    confirm.mockResolvedValue(false)
    renderNotice('InProgress')
    await userEvent.setup().click(screen.getByRole('button', { name: 'Buscar jugadores' }))
    await waitFor(() => expect(confirm).toHaveBeenCalled())
    expect(setSeeking).not.toHaveBeenCalled()
  })

  it('links the help for the search from the notice', () => {
    renderNotice('InProgress')
    expect(screen.getByRole('button', { name: 'Cómo funciona la búsqueda de jugadores' })).toBeInTheDocument()
  })

  it('cannot turn it on with every seat taken, and says why', () => {
    renderNotice('InProgress', true, { maxPlayers: 5, playerCount: 5 })
    expect(screen.getByRole('button', { name: 'Buscar jugadores' })).toBeDisabled()
    // A full sentence in its own line, and it says why: no seat is free.
    expect(
      screen.getByText(/La mesa está completa, así que no se puede buscar jugadores: no queda ningún lugar libre\./),
    ).toBeInTheDocument()
  })
})
