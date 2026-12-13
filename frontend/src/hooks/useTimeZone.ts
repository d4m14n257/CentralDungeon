import { useMe } from '@/features/users'
import { browserTimeZone } from '@/lib/date'

/**
 * The IANA time zone every hour on screen is shown and entered in: the one the reader chose in
 * their profile, or the browser's while they have none (or while the session is still loading).
 *
 * One hook for the whole application so that a schedule typed and a schedule read agree on the zone.
 * It reads the session's own account, which is already loaded for the shell and is rewritten the
 * moment the zone is saved, so a change shows everywhere without another request.
 *
 * @returns an IANA zone name such as `America/Argentina/Buenos_Aires`
 */
export function useTimeZone(): string {
  const { data } = useMe()
  return data?.timeZone ?? browserTimeZone()
}
