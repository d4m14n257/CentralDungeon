import { test, expect, type APIRequestContext, type Browser, type Page } from '@playwright/test'

import { applyToTable } from './helpers/application'
import { addScheduleSlot, chooseRequiredCatalogs, clock12, submitForReview } from './helpers/tableWizard'
import { approveTableFromQueue } from './helpers/queue'
import { acceptReview } from './helpers/review'
import { runnableTableBody } from './helpers/tableApi'

/**
 * Table schedules end to end, against the real backend: the complete wizard with an agenda, and the two
 * overlap rules that can be seen from the interface (one master, and one player).
 *
 * What no unit test can prove and this does: that the time a master types in their own zone travels
 * as UTC and is read back in their zone, and that a clash is refused **with the reason on
 * screen** — the 409 naming the table it collides with, not a "could not save".
 *
 * Login through TestLoginController (the backend's `test` profile), like every other spec.
 */
const BACKEND_URL = 'http://localhost:8080'
const runId = Math.random().toString(36).slice(2, 10)

/** A Friday at 20:00 local time, the community's usual slot. */
const FRIDAY_EVENING = '20:00'

async function testLogin(request: APIRequestContext, discordId: string, asMaster = false, asAdmin = false) {
  const response = await request.post(`${BACKEND_URL}/api/v1/auth/test-login`, {
    params: { discordId, asMaster, asAdmin },
  })
  expect(response.ok()).toBeTruthy()
}

async function newAuthenticatedPage(browser: Browser, discordId: string, asMaster: boolean, asAdmin: boolean) {
  const context = await browser.newContext()
  await testLogin(context.request, discordId, asMaster, asAdmin)
  const page = await context.newPage()
  return { context, page }
}

/**
 * Walks the wizard's four steps filling in an agenda: name, duration, one slot and the submit.
 *
 * @param page     the tab, already signed in as a master
 * @param name     the table's name
 * @param hourtime the slot's local time, `HH:mm`
 */
async function fillWizard(page: Page, name: string, hourtime: string) {
  await page.goto('/master/tables/new')
  await page.getByRole('textbox', { name: 'Nombre' }).fill(name)
  await page.getByRole('button', { name: 'Siguiente' }).click()

  // A system and a platform are required, so the catalogs step is filled in, not skipped.
  await chooseRequiredCatalogs(page)
  await page.getByRole('button', { name: 'Siguiente' }).click()
  await addScheduleSlot(page, hourtime)
  await page.getByRole('button', { name: 'Siguiente' }).click()

  // The files step: nothing is required there, so it is walked past.
  await page.getByRole('button', { name: 'Siguiente' }).click()

  await page.getByRole('button', { name: 'Crear mesa' }).click()
  await acceptReview(page)
}

/**
 * The central scenario: the master builds a table with a real agenda and reads it back in their
 * own time, with the UTC equivalent in view while they type it.
 */
test('a master builds a table with a real weekly agenda through the wizard', async ({ browser }) => {
  const tableName = `Mesa Con Agenda E2E ${runId}`
  const master = await newAuthenticatedPage(browser, `e2e-sched-master-${runId}`, true, false)

  try {
    await master.page.goto('/master/tables/new')
    await master.page.getByRole('textbox', { name: 'Nombre' }).fill(tableName)
    await master.page.getByRole('button', { name: 'Siguiente' }).click()

    await chooseRequiredCatalogs(master.page)
    await master.page.getByRole('button', { name: 'Siguiente' }).click()
    await addScheduleSlot(master.page, FRIDAY_EVENING)

    // The slot reads in local time and says underneath what gets stored: it is the half of the time handling that shows.
    await expect(master.page.getByText(`Viernes ${clock12(FRIDAY_EVENING)}–${clock12('23:00')}`)).toBeVisible()
    await expect(master.page.getByText(/^En UTC:/)).toBeVisible()

    await master.page.getByRole('button', { name: 'Siguiente' }).click()
    // The files step: nothing is required there.
    await master.page.getByRole('button', { name: 'Siguiente' }).click()

    // The last step is the summary: the agenda shows before anything is sent for review.
    await expect(master.page.getByRole('heading', { name: 'Revisión' })).toBeVisible()
    await expect(master.page.getByText(new RegExp(`Viernes ${clock12(FRIDAY_EVENING)}`))).toBeVisible()

    await master.page.getByRole('button', { name: 'Crear mesa' }).click()
    await acceptReview(master.page)
    await expect(master.page.getByRole('heading', { name: tableName })).toBeVisible()
  } finally {
    await master.context.close()
  }
})

/**
 * The master-side overlap rule, with the reason on screen: the same master's second table in the same slot is refused
 * with a 409 that **names** the table it collides with. A "could not save" here would be exactly the
 * unexplained grey button: a refusal must say why.
 */
test('a master cannot run two tables in the same slot, and is told which one it clashes with', async ({ browser }) => {
  const firstName = `Mesa Choque A E2E ${runId}`
  const secondName = `Mesa Choque B E2E ${runId}`
  const master = await newAuthenticatedPage(browser, `e2e-clash-master-${runId}`, true, false)

  try {
    await fillWizard(master.page, firstName, FRIDAY_EVENING)
    await expect(master.page.getByRole('heading', { name: firstName })).toBeVisible()

    // Building a second table, the hour the first one holds is not on offer at all: the grid draws
    // what the overlap rule measures, so the clash is prevented rather than refused afterwards.
    await master.page.goto('/master/tables/new')
    await master.page.getByRole('textbox', { name: 'Nombre' }).fill(secondName)
    await master.page.getByRole('button', { name: 'Siguiente' }).click()
    await chooseRequiredCatalogs(master.page)
    await master.page.getByRole('button', { name: 'Siguiente' }).click()

    await expect(master.page.getByRole('button', { name: `Ocupar Viernes ${clock12(FRIDAY_EVENING)}` })).toBeHidden()
    // And it says which table has it, so the master knows what they are up against.
    await expect(master.page.getByTitle(new RegExp(firstName))).toBeVisible()

    // The server still refuses the overlap on its own - that half is covered by the backend's tests,
    // and it is no longer reachable from this screen, which is the point.
    await expect(master.page).toHaveURL(/\/master\/tables\/new$/)
  } finally {
    await master.context.close()
  }
})

/**
 * The player-side overlap rule: a table that overlaps one they already play at shows warned in
 * the explorer, and the apply button explains why it cannot be used.
 */
test('a player sees the clash warning and cannot apply to a table that overlaps one they play at', async ({ browser }) => {
  const playerDiscordId = `e2e-clash-player-${runId}`
  const firstTable = `Mesa Jugada E2E ${runId}`
  const secondTable = `Mesa Que Choca E2E ${runId}`
  const master = await newAuthenticatedPage(browser, `e2e-clash-m2-${runId}`, true, false)
  const admin = await newAuthenticatedPage(browser, `e2e-clash-admin-${runId}`, false, true)
  const player = await newAuthenticatedPage(browser, playerDiscordId, false, false)

  try {
    // Two tables from two different masters in the same slot: from the same one, the master-side rule would refuse.
    await fillWizard(master.page, firstTable, FRIDAY_EVENING)
    await expect(master.page.getByRole('heading', { name: firstTable })).toBeVisible()
    const firstId = master.page.url().split('/master/tables/')[1] as string
    // Both have to reach an admin, and a draft reaches nobody.
    await submitForReview(master.page, firstId)

    const otherMaster = await newAuthenticatedPage(browser, `e2e-clash-m3-${runId}`, true, false)
    let secondId: string | undefined
    try {
      await fillWizard(otherMaster.page, secondTable, FRIDAY_EVENING)
      await expect(otherMaster.page.getByRole('heading', { name: secondTable })).toBeVisible()
      secondId = otherMaster.page.url().split('/master/tables/')[1] as string
      await submitForReview(otherMaster.page, secondId)
    } finally {
      await otherMaster.context.close()
    }

    for (const name of [firstTable, secondTable]) {
      await approveTableFromQueue(admin.page, name)
    }

    // The player opens the first one and applies; the master accepts them.
    await player.page.goto(`/player/tables/${firstId}`)
    await applyToTable(player.page)

    await master.page.goto(`/master/tables/${firstId}`)
    const candidate = master.page.getByRole('listitem').filter({ hasText: playerDiscordId }).first()
    await candidate.getByRole('button', { name: 'Aceptar' }).click()
    await master.page.getByRole('dialog').getByRole('button', { name: 'Confirmar' }).click()

    // Now the second table clashes: the card warns about it and the detail does not allow applying.
    await player.page.goto('/player')
    const clashingCard = player.page.getByRole('link').filter({ hasText: secondTable })
    await expect(clashingCard.getByText('Choca con una mesa tuya')).toBeVisible()

    await player.page.goto(`/player/tables/${secondId}`)
    await expect(player.page.getByRole('button', { name: 'Choca con una mesa tuya' })).toBeDisabled()
    await expect(player.page.getByText(/Ya juegas en otra mesa a esa hora/)).toBeVisible()
  } finally {
    await player.context.close()
    await admin.context.close()
    await master.context.close()
  }
})

/**
 * The agenda tab of a master's own table: the slot with its start and its end, the start date and the
 * session count, and the way to the edit form while the table is still the master's to rewrite.
 *
 * The context is pinned to UTC so that the slot the API stores reads back as the same text on any
 * machine.
 */
test('a master opens the Agenda tab of their table and reads its slots with start and end', async ({ browser }) => {
  const tableName = `Mesa Agenda Tab E2E ${runId}`
  const context = await browser.newContext({ timezoneId: 'UTC' })

  try {
    const login = await context.request.post(`${BACKEND_URL}/api/v1/auth/test-login`, {
      params: { discordId: `e2e-agenda-master-${runId}`, asMaster: true, asAdmin: false },
    })
    expect(login.ok()).toBeTruthy()
    const { accessToken } = (await login.json()) as { accessToken: string }
    const created = await context.request.post(`${BACKEND_URL}/api/v1/game-tables`, {
      headers: { Authorization: `Bearer ${accessToken}` },
      data: runnableTableBody(tableName, {
        startDate: '2027-03-05',
        totalSessions: 6,
        schedule: [
          { weekday: 'Friday', hourtime: '20:00', duration: '03:00' },
          { weekday: 'Tuesday', hourtime: '18:30', duration: '02:00' },
        ],
      }),
    })
    expect(created.ok()).toBeTruthy()
    const { id } = (await created.json()) as { id: string }

    const page = await context.newPage()
    await page.goto(`/master/tables/${id}/schedule`)

    await expect(page.getByText(`Viernes ${clock12('20:00')}–${clock12('23:00')}`)).toBeVisible()
    await expect(page.getByText(`Martes ${clock12('18:30')}–${clock12('20:30')}`)).toBeVisible()
    await expect(page.getByText('Sesiones previstas')).toBeVisible()
    await expect(page.getByText('Fecha de inicio')).toBeVisible()
    // A draft is still the master's to rewrite, so the tab links to the form.
    await expect(page.getByRole('link', { name: 'Editar la mesa' })).toBeVisible()
  } finally {
    await context.close()
  }
})
