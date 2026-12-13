import { expect, type Page } from '@playwright/test'

/**
 * The steps of the create-table wizard that every spec has to walk through, in one place.
 *
 * Six specs had their own copy of "fill the name and press Siguiente three times", which worked for
 * as long as the wizard asked for nothing else. Then three things became required — a system, a
 * platform and at least one weekly slot — and all six copies broke at once. They live here now so
 * the next requirement is one edit.
 */

/** The seeded values (V3__catalog_seed.sql), so a spec never depends on data it did not create. */
const A_SYSTEM = 'D&D 5e'
const A_PLATFORM = 'Discord'

/**
 * Picks the three catalogs the table cannot be created without.
 *
 * Call it while the wizard is on step 2. Tags are part of the list: they used to be optional and are not any more.
 *
 * @param page the master's page, on the catalogs step
 */
export async function chooseRequiredCatalogs(page: Page): Promise<void> {
  // Filtered by their placeholder rather than found by label: the pickers put their caption in a
  // paragraph, not a <label>, so `getByLabel` finds nothing. Worth fixing in the component one day.
  await page.getByRole('combobox').filter({ hasText: 'Elige un sistema' }).click()
  await page.getByRole('option', { name: A_SYSTEM, exact: true }).click()
  await page.getByRole('combobox').filter({ hasText: 'Elige un tag' }).click()
  await page.getByRole('option').first().click()
  await page.getByRole('combobox').filter({ hasText: 'Elige una plataforma' }).click()
  await page.getByRole('option', { name: A_PLATFORM, exact: true }).click()
}

/**
 * Claims one weekly slot by clicking it on the grid.
 *
 * That is the only way in: the day-and-hour form is gone, because having it *and* the
 * grid meant two ways to do one thing. The slot is born three hours long, which is the default the
 * editor gives it.
 *
 * **A spec that creates two tables for the same master has to give them different days.** The rule that
 * refuses a master two live tables with overlapping agendas applies, and every table carries an agenda,
 * so two built on the same day would collide - which is the rule working, not a broken spec.
 *
 * @param page     the master's page, on the schedule step
 * @param hourtime the local start time as `HH:mm`; the grid labels it on a 12-hour clock
 * @param weekday  the day, as the grid spells it
 */
export async function addScheduleSlot(page: Page, hourtime: string, weekday = 'Viernes'): Promise<void> {
  await page.getByRole('button', { name: `Ocupar ${weekday} ${clock12(hourtime)}` }).click()
}

/**
 * A 24-hour `HH:mm` the way the interface writes it in Spanish: `20:00` is `8:00 p. m.`.
 *
 * Specs keep thinking in 24-hour times, which is what the API and the time inputs speak, and use this
 * only where they read a label off the screen.
 *
 * @param hourtime the time as `HH:mm`
 * @returns the 12-hour clock text with `a. m.` or `p. m.`
 */
export function clock12(hourtime: string): string {
  const [hours = 0, minutes = 0] = hourtime.split(':').map(Number)
  return `${hours % 12 || 12}:${String(minutes).padStart(2, '0')} ${hours >= 12 ? 'p. m.' : 'a. m.'}`
}

/**
 * Sends a freshly created table to review, which is what makes it exist for an admin.
 *
 * **Every spec that approves a table needs this now.** A table is born in `Draft` — only its master
 * sees it, it appears in no listing and no admin is told about it — so the create-then-approve
 * sequence that worked for a year stopped working the day `Draft` arrived: `/admin/queue` has no
 * row to take, and the API answers the approval with a 409. Here for the same reason
 * {@link chooseRequiredCatalogs} is: nine specs had the same two lines and all nine broke at once.
 *
 * @param page    the master's page
 * @param tableId the table to send
 */
export async function submitForReview(page: Page, tableId: string): Promise<void> {
  await page.goto(`/master/tables/${tableId}`)
  const send = page.getByRole('button', { name: 'Enviar a revisión' })
  await send.click()
  const confirm = page.getByRole('dialog')
  await confirm.getByRole('button', { name: 'Confirmar' }).click()
  await expect(confirm).toBeHidden()
  await expect(send).toBeHidden()
}
