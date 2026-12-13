import { describe, expect, it } from 'vitest'

import { countriesIn } from './countries'
import { timeZoneOptions, timeZonesOfCountry } from './timeZones'

describe('timeZonesOfCountry', () => {
  it('knows every country the selector offers except the two uninhabited ones', () => {
    const uncovered = countriesIn('en')
      .map((country) => country.code)
      .filter((code) => timeZonesOfCountry(code).length === 0)

    expect(uncovered.sort()).toEqual(['BV', 'HM'])
  })

  it('lists every zone of a country that spans several', () => {
    expect(timeZonesOfCountry('AR')).toContain('America/Argentina/Buenos_Aires')
    expect(timeZonesOfCountry('AR').length).toBeGreaterThan(1)
    expect(timeZonesOfCountry('UY')).toEqual(['America/Montevideo'])
  })

  it('answers nothing for an unknown or empty code', () => {
    expect(timeZonesOfCountry('')).toEqual([])
    expect(timeZonesOfCountry('ZZ')).toEqual([])
  })
})

describe('timeZoneOptions', () => {
  it('puts the chosen country zones first and every other zone after them', () => {
    const options = timeZoneOptions('ES', 'en')
    const ofCountry = timeZonesOfCountry('ES')

    expect(options.slice(0, ofCountry.length).map((option) => option.value)).toEqual([...ofCountry])
    expect(options.length).toBeGreaterThan(ofCountry.length + 100)
  })

  it('leads with the country zones in the tz database order, not alphabetically', () => {
    expect(timeZoneOptions('US', 'en')[0]?.value).toBe(timeZonesOfCountry('US')[0])
  })

  it('has no country lead when none is chosen', () => {
    expect(timeZoneOptions('', 'en')[0]?.value).toBe(Intl.supportedValuesOf('timeZone')[0])
  })

  it('never offers the same zone twice', () => {
    const values = timeZoneOptions('AR', 'en').map((option) => option.value)

    expect(new Set(values).size).toBe(values.length)
  })

  it('labels each zone with its city and its offset', () => {
    const buenosAires = timeZoneOptions('AR', 'en').find((option) => option.value === 'America/Argentina/Buenos_Aires')

    expect(buenosAires?.label).toBe('Buenos Aires (GMT-3)')
  })

  it('keeps the selected value in the list even when the runtime does not name it', () => {
    const values = timeZoneOptions('ES', 'en', 'Etc/GMT+5').map((option) => option.value)

    expect(values).toContain('Etc/GMT+5')
  })
})
