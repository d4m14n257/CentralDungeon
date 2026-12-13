import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useForm } from 'react-hook-form'
import { describe, expect, it } from 'vitest'

import '@/providers/i18n'
import { Form } from '@/components/ui/form'

import type { CompleteOnboardingForm } from '../schemas'
import { ProfileFields } from './ProfileFields'

let current: () => CompleteOnboardingForm = () => ({ name: '', country: '', timeZone: '' })

function Harness({ timeZone, picked = false }: { timeZone: string; picked?: boolean }) {
  const form = useForm<CompleteOnboardingForm>({ defaultValues: { name: 'Ana', country: 'AR', timeZone } })
  current = form.getValues
  return (
    <Form {...form}>
      <ProfileFields form={form} timeZonePicked={picked} />
    </Form>
  )
}

async function choose(select: string, option: string) {
  await userEvent.click(screen.getByRole('combobox', { name: select }))
  await userEvent.click(await screen.findByRole('option', { name: option }))
}

describe('ProfileFields time zone', () => {
  it('shows the suggested zone it starts with, named by its city and offset', () => {
    render(<Harness timeZone="America/Argentina/Buenos_Aires" />)

    expect(screen.getByRole('combobox', { name: 'Zona horaria' })).toHaveTextContent('Buenos Aires (GMT-3)')
  })

  it('moves a zone that was only the suggestion to the first zone of a newly chosen country', async () => {
    render(<Harness timeZone="America/Argentina/Buenos_Aires" />)

    await choose('País', 'Uruguay')

    expect(current().timeZone).toBe('America/Montevideo')
  })

  it('keeps the zone the person picked themselves when the country changes', async () => {
    render(<Harness timeZone="America/Argentina/Buenos_Aires" />)

    await choose('Zona horaria', 'Tokyo (GMT+9)')
    await choose('País', 'Uruguay')

    expect(current().timeZone).toBe('Asia/Tokyo')
  })

  it('keeps a zone that was already chosen before the form opened', async () => {
    render(<Harness timeZone="Europe/Madrid" picked />)

    await choose('País', 'Uruguay')

    expect(current().timeZone).toBe('Europe/Madrid')
  })
})
