import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import '@/providers/i18n'
import { AdminTableDecisions, hasAdminDecisions } from './AdminTableDecisions'

const idle = { mutate: vi.fn(), isPending: false, error: null }
const finishNow = vi.fn()
const confirm = vi.fn()

vi.mock('@/features/tables', () => ({
  JustifiedTableActionDialog: () => null,
  useApproveTable: () => idle,
  useRequestChanges: () => idle,
  useCancelTable: () => idle,
  useFinishTable: () => ({ mutate: finishNow, isPending: false }),
}))
vi.mock('@/features/help', () => ({ HelpLink: () => null }))
vi.mock('@/hooks/useConfirm', () => ({ useConfirm: () => confirm, useConfirmOpen: () => false }))

describe('AdminTableDecisions', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    confirm.mockResolvedValue(true)
  })

  /** An admin who read the table resolves its review from it - approve, or send it back. */
  it('offers approving, asking for changes and cancelling while the table is in review', () => {
    render(
      <>
        <AdminTableDecisions table={{ id: 't1', name: 'La Cripta', status: 'Preparation' }} only="safe" />
        <AdminTableDecisions table={{ id: 't1', name: 'La Cripta', status: 'Preparation' }} only="destructive" />
      </>,
    )

    expect(screen.getByRole('button', { name: 'Aprobar' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Pedir cambios' })).toBeInTheDocument()
    // And cancelling, for a table in review that has no fix: all of it in the one notice.
    expect(screen.getByRole('button', { name: 'Cancelar mesa' })).toBeInTheDocument()
  })

  /** The destructive half is drawn on its own, so the notice can put it apart at the right. */
  it('draws the cancellation only in its destructive half', () => {
    render(<AdminTableDecisions table={{ id: 't1', name: 'La Cripta', status: 'Preparation' }} only="safe" />)

    expect(screen.queryByRole('button', { name: 'Cancelar mesa' })).not.toBeInTheDocument()
  })

  /** Reviewing only exists in review; a running table can still be cancelled, with its reason. */
  it('offers only cancelling once the table is running', () => {
    render(<AdminTableDecisions table={{ id: 't1', name: 'La Cripta', status: 'InProgress' }} only="destructive" />)

    expect(screen.queryByRole('button', { name: 'Aprobar' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Cancelar mesa' })).toBeInTheDocument()
  })

  /** Finishing a running table is the admin's act now: a master asks for it, the admin does it outright. */
  it('offers finishing a running table, after confirming it', async () => {
    render(<AdminTableDecisions table={{ id: 't1', name: 'La Cripta', status: 'InProgress' }} only="safe" />)

    await userEvent.setup().click(screen.getByRole('button', { name: 'Finalizar mesa' }))

    expect(confirm).toHaveBeenCalledWith(expect.objectContaining({ title: '¿Finalizar «La Cripta»?' }))
    await waitFor(() => expect(finishNow).toHaveBeenCalled())
  })

  it('offers finishing nowhere else', () => {
    render(<AdminTableDecisions table={{ id: 't1', name: 'La Cripta', status: 'Opened' }} only="safe" />)

    expect(screen.queryByRole('button', { name: 'Finalizar mesa' })).not.toBeInTheDocument()
  })

  /** A table waiting on a master's request can still be cancelled, as with a pause request. */
  it.each(['FinishRequested', 'CancelRequested'] as const)('keeps the direct cancel while %s waits on an answer', (status) => {
    render(<AdminTableDecisions table={{ id: 't1', name: 'La Cripta', status }} only="destructive" />)

    expect(screen.getByRole('button', { name: 'Cancelar mesa' })).toBeInTheDocument()
  })

  /**
   * A table nobody ever saw is removed, not cancelled, and a closed one is a record: neither
   * has a decision left, so the tab says so instead of drawing an empty block.
   */
  it('has nothing to decide for a table without masters or one already closed', () => {
    expect(hasAdminDecisions('Unassigned')).toBe(false)
    expect(hasAdminDecisions('Finished')).toBe(false)
    expect(hasAdminDecisions('Canceled')).toBe(false)
    expect(hasAdminDecisions('Preparation')).toBe(true)
  })
})
