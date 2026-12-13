import { useMemo, useRef, useState } from 'react'
import type { UseFormReturn } from 'react-hook-form'
import { useTranslation } from 'react-i18next'

import { FormControl, FormDescription, FormField, FormItem, FormLabel, FormMessage } from '@/components/ui/form'
import { Input } from '@/components/ui/input'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { countriesIn } from '@/lib/countries'
import { timeZoneOptions, timeZonesOfCountry } from '@/lib/timeZones'

import type { CompleteOnboardingForm } from '../schemas'

interface ProfileFieldsProps {
  /** The form that owns the two fields; the caller builds it and decides what submitting does. */
  form: UseFormReturn<CompleteOnboardingForm>
  /**
   * Whether the zone in the form is one the person already chose, as opposed to the browser's
   * suggestion. A chosen zone is never replaced when the country changes. Defaults to false, which
   * is what onboarding is.
   */
  timeZonePicked?: boolean
}

/**
 * The display name, country and time zone inputs, shared by the onboarding step and the profile edit so the
 * two cannot drift apart. It renders fields only: the frame, the confirmation and the
 * mutation belong to whoever mounts it.
 *
 * The zone list leads with the chosen country's zones. Changing the country moves the zone to that
 * country's first one only while the zone is still the suggestion; once the person has picked one,
 * it stays.
 *
 * @param props.form           the form holding `name`, `country` and `timeZone`
 * @param props.timeZonePicked whether the form's zone was already a deliberate choice
 */
export function ProfileFields({ form, timeZonePicked = false }: ProfileFieldsProps) {
  const { t, i18n } = useTranslation('users')
  // Named and sorted in the reader's language: the alphabet changes with it.
  const countries = useMemo(() => countriesIn(i18n.language), [i18n.language])
  const country = form.watch('country')
  // The value the form started with stays in the list even if the runtime names it differently.
  const [initialTimeZone] = useState(() => form.getValues('timeZone'))
  const zones = useMemo(() => timeZoneOptions(country, i18n.language, initialTimeZone), [country, i18n.language, initialTimeZone])
  const zonePicked = useRef(timeZonePicked)

  /** A new country moves a zone that was only the suggestion to that country's own first zone. */
  function followCountry(code: string) {
    const [first] = timeZonesOfCountry(code)
    if (!zonePicked.current && first && !timeZonesOfCountry(code).includes(form.getValues('timeZone'))) {
      form.setValue('timeZone', first, { shouldDirty: true, shouldValidate: true })
    }
  }

  return (
    <>
      <FormField
        control={form.control}
        name="name"
        render={({ field }) => (
          <FormItem>
            <FormLabel>{t('profileForm.nameLabel')}</FormLabel>
            <FormControl>
              <Input placeholder={t('profileForm.namePlaceholder')} {...field} />
            </FormControl>
            <FormMessage />
          </FormItem>
        )}
      />
      <FormField
        control={form.control}
        name="country"
        render={({ field }) => (
          <FormItem>
            <FormLabel>{t('profileForm.countryLabel')}</FormLabel>
            <Select
              onValueChange={(code) => {
                field.onChange(code)
                followCountry(code)
              }}
              value={field.value}
            >
              <FormControl>
                <SelectTrigger className="w-full">
                  <SelectValue placeholder={t('profileForm.countryPlaceholder')} />
                </SelectTrigger>
              </FormControl>
              <SelectContent>
                {countries.map((country) => (
                  <SelectItem key={country.code} value={country.code}>
                    {country.name}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
            <FormMessage />
          </FormItem>
        )}
      />
      <FormField
        control={form.control}
        name="timeZone"
        render={({ field }) => (
          <FormItem>
            <FormLabel>{t('profileForm.timeZoneLabel')}</FormLabel>
            <Select
              onValueChange={(zone) => {
                // The list re-renders with the country, and for a moment the native select under
                // Radix has no option for the value just set and reports an empty one. A person can
                // never pick "nothing", so that is the list catching up and not a choice.
                if (zone === '') return
                zonePicked.current = true
                field.onChange(zone)
              }}
              value={field.value}
            >
              <FormControl>
                <SelectTrigger className="w-full">
                  <SelectValue placeholder={t('profileForm.timeZonePlaceholder')} />
                </SelectTrigger>
              </FormControl>
              <SelectContent>
                {zones.map((zone) => (
                  <SelectItem key={zone.value} value={zone.value}>
                    {zone.label}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
            <FormDescription>{t('profileForm.timeZoneHint')}</FormDescription>
            <FormMessage />
          </FormItem>
        )}
      />
    </>
  )
}
