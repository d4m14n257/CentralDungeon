import { COUNTRY_TIME_ZONES } from './countryTimeZones'

/** One entry of the time-zone selector. */
export interface TimeZoneOption {
  /** The IANA id, which is what is stored and sent. */
  value: string
  /** The zone's city and its current offset, e.g. `Buenos Aires (GMT-3)`. */
  label: string
}

/**
 * The zones a country spans, in the tz database's order.
 *
 * @param country an ISO 3166-1 alpha-2 code, or empty while none is chosen
 * @returns its IANA zones, or none for an unknown code
 */
export function timeZonesOfCountry(country: string): readonly string[] {
  return COUNTRY_TIME_ZONES[country] ?? []
}

/**
 * Whether the runtime knows a zone, which is what the backend will ask too.
 *
 * @param timeZone the candidate IANA id
 * @returns true when `Intl` accepts it
 */
export function isTimeZone(timeZone: string): boolean {
  try {
    new Intl.DateTimeFormat('en', { timeZone })
    return true
  } catch {
    return false
  }
}

/** A zone as a person names it: its city, without the region path. */
function cityOf(timeZone: string): string {
  return (timeZone.split('/').pop() ?? timeZone).replaceAll('_', ' ')
}

/** The offset a zone has right now, as `GMT-3`. */
function currentOffset(timeZone: string, locale: string): string {
  const parts = new Intl.DateTimeFormat(locale, { timeZone, timeZoneName: 'shortOffset' }).formatToParts(new Date())
  return parts.find((part) => part.type === 'timeZoneName')?.value ?? ''
}

/**
 * Every zone the selector offers: the chosen country's first, then all the others.
 *
 * `Intl.supportedValuesOf` and the tz database sometimes spell the same zone differently
 * (`America/Buenos_Aires` and `America/Argentina/Buenos_Aires`), so an entry is dropped when an
 * earlier one already reads the same, which keeps one "Buenos Aires" in the list and not two. The
 * current value is always present, even if the runtime does not list it, so the select never shows
 * a blank for a zone the person already has.
 *
 * @param country  the ISO country code that is chosen, or empty
 * @param locale   the BCP-47 locale the offsets are written in
 * @param selected the value in the field now, kept in the list when it is not otherwise there
 * @returns the options, the country's zones leading
 */
export function timeZoneOptions(country: string, locale: string, selected = ''): TimeZoneOption[] {
  // The selected value goes last: it only matters when the runtime lists it nowhere else.
  const ids = [...timeZonesOfCountry(country), ...Intl.supportedValuesOf('timeZone'), ...(selected ? [selected] : [])]
  const options: TimeZoneOption[] = []
  const seenIds = new Set<string>()
  const seenLabels = new Set<string>()
  for (const id of ids) {
    if (seenIds.has(id) || !isTimeZone(id)) continue
    seenIds.add(id)
    const label = `${cityOf(id)} (${currentOffset(id, locale)})`
    // The selected value is exempt from the label dedupe: it must be found by its own id.
    if (id !== selected && seenLabels.has(label)) continue
    seenLabels.add(label)
    options.push({ value: id, label })
  }
  return options
}
