import { renderHook } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'

import { browserTimeZone } from '@/lib/date'

import { useTimeZone } from './useTimeZone'

const account = vi.hoisted(() => ({ data: undefined as { timeZone: string | null } | undefined }))

// The suite-wide stand-in answers with the browser zone; this file is about the real hook.
vi.unmock('@/hooks/useTimeZone')
vi.mock('@/features/users', () => ({ useMe: () => account }))

describe('useTimeZone', () => {
  it('is the zone the person chose', () => {
    account.data = { timeZone: 'Europe/Madrid' }

    expect(renderHook(() => useTimeZone()).result.current).toBe('Europe/Madrid')
  })

  it('falls back to the browser zone while they have none', () => {
    account.data = { timeZone: null }

    expect(renderHook(() => useTimeZone()).result.current).toBe(browserTimeZone())
  })

  it('falls back to the browser zone while the account is still loading', () => {
    account.data = undefined

    expect(renderHook(() => useTimeZone()).result.current).toBe(browserTimeZone())
  })
})
