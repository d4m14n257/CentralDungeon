import { describe, expect, it } from 'vitest'

import { completeOnboardingSchema } from './schemas'

const VALID = { name: 'Ana', country: 'AR', timeZone: 'America/Argentina/Buenos_Aires' }

describe('completeOnboardingSchema', () => {
  /** An unchosen country is a missing answer, like the name, and not a malformed code. */
  it('asks for the country as required when it is empty', () => {
    const result = completeOnboardingSchema.safeParse({ ...VALID, country: '' })

    expect(result.error?.issues[0]?.message).toBe('Esto es obligatorio')
  })

  it('accepts a two-letter code and a real zone', () => {
    expect(completeOnboardingSchema.safeParse(VALID).success).toBe(true)
  })

  it('asks for the time zone as required when it is empty', () => {
    const result = completeOnboardingSchema.safeParse({ ...VALID, timeZone: '' })

    expect(result.error?.issues[0]?.message).toBe('Esto es obligatorio')
  })

  it('refuses a zone the runtime does not know', () => {
    expect(completeOnboardingSchema.safeParse({ ...VALID, timeZone: 'Mars/Olympus_Mons' }).success).toBe(false)
  })
})
