import { test, expect, type Page } from '@playwright/test'

async function signIn(page: Page, user: string) {
  await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible()
  await page.getByLabel('Username').fill(user)
  await page.getByLabel('Password').fill('synthetic-browser-password')
  await expect(page.getByLabel('Username')).toHaveValue(user)
  await page.getByRole('button', { name: 'Continue' }).click()
  await expect(page.getByRole('button', { name: 'Journey planner' })).toBeVisible()
}

test('plan, select a leg, reserve and check in', async ({ page }) => {
  await page.goto('/')
  await signIn(page, 'passenger')
  await page.getByRole('button', { name: 'Journey planner' }).click()
  await page.getByRole('button', { name: 'Find earliest arrival' }).click()
  await page.getByRole('button', { name: 'Book', exact: true }).first().click()
  await page.getByRole('button', { name: 'Reserve', exact: true }).click()
  await expect(page.getByText('CONFIRMED')).toBeVisible()
  await page.getByRole('button', { name: 'Get ticket' }).first().click()
  const code = await page.getByLabel('Short-lived ticket code').inputValue()
  const trip = await page.getByLabel('Trip', { exact: true }).inputValue()
  await Promise.all([page.waitForResponse(r => r.url().endsWith('/api/logout')), page.getByRole('button', { name: 'Sign out' }).click()])
  await signIn(page, 'inspector')
  await page.getByRole('button', { name: 'Check in' }).click()
  await page.getByLabel('Trip ID').fill(trip)
  await page.getByLabel('Ticket code').fill(code)
  await page.getByRole('button', { name: 'Check in', exact: true }).last().click()
  await expect(page.getByText('Ticket accepted')).toBeVisible()
})

test('dispatcher previews and publishes an idempotent timetable', async ({ page, request }) => {
  const login = await request.post('/api/login', { data: { username: 'dispatcher', password: 'synthetic-browser-password' } })
  const token = (await login.json()).token
  const headers = { Authorization: 'Bearer ' + token }
  const route = await (await request.post('/api/routes', { headers, data: { name: 'Browser route', originId: 'north', destinationId: 'south' } })).json()
  const vehicle = await (await request.post('/api/vehicles', { headers, data: { name: 'Browser vehicle', capacity: 12 } })).json()
  const date = new Date(Date.now() + 4 * 86400000).toISOString().slice(0, 10)
  const calendar = await (await request.post('/api/calendars', { headers, data: { name: 'Browser calendar', zone: 'UTC', startDate: date, endDate: date, weekdayMask: 127 } })).json()
  const csv = 'route_id,vehicle_id,calendar_id,local_departure,duration_seconds,service_date\n'
    + [route.id, vehicle.id, calendar.id, '12:00', 600, date].join(',')
  await page.goto('/')
  await signIn(page, 'dispatcher')
  await page.getByRole('button', { name: 'Operations' }).click()
  await page.getByLabel('CSV', { exact: true }).fill(csv)
  await page.getByRole('button', { name: 'Preview', exact: true }).click()
  await page.getByRole('button', { name: 'Confirm publication' }).click()
  await expect(page.getByText('Published 1 services.')).toBeVisible()
  await page.getByRole('button', { name: 'Preview', exact: true }).click()
  await page.getByRole('button', { name: 'Confirm publication' }).click()
  await expect(page.getByText('Published 0 services.')).toBeVisible()
})
