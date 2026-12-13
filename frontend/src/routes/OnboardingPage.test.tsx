import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import '@/providers/i18n'
import { ConfirmDialogProvider } from '@/components/ConfirmDialog'
import { queryClient } from '@/config/query'
import { acceptReview } from '@/test/review'

import { OnboardingPage } from './OnboardingPage'

const completeOnboarding = vi.hoisted(() => vi.fn())

vi.mock('@/features/users/api/usersApi', () => ({ usersApi: { completeOnboarding } }))

beforeEach(() => {
  completeOnboarding.mockReset()
  completeOnboarding.mockResolvedValue({ id: 'user-1' })
  queryClient.clear()
})

describe('OnboardingPage', () => {
  /** The zone is suggested from the browser and the person confirms it with the rest. */
  it('sends the name, the country and the zone it suggested', async () => {
    render(
      <QueryClientProvider client={queryClient}>
        <ConfirmDialogProvider>
          <OnboardingPage />
        </ConfirmDialogProvider>
      </QueryClientProvider>,
    )

    await userEvent.type(screen.getByLabelText('Nombre a mostrar'), 'Ana')
    await userEvent.click(screen.getByRole('combobox', { name: 'País' }))
    await userEvent.click(await screen.findByRole('option', { name: 'Argentina' }))
    await userEvent.click(screen.getByRole('button', { name: 'Continuar' }))
    await acceptReview()

    await waitFor(() => expect(completeOnboarding).toHaveBeenCalled())
    // Choosing a country moves the suggested zone (the browser's) to that country's own first one.
    expect(completeOnboarding.mock.calls[0]?.[0]).toEqual({ name: 'Ana', country: 'AR', timeZone: 'America/Argentina/Buenos_Aires' })
  })
})
