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

test('imported service can be planned, reserved and checked in', async ({ page, request }) => {
  const login = await request.post('/api/login', { data: { username: 'dispatcher', password: 'synthetic-browser-password' } })
  const token = (await login.json()).token
  const headers = { Authorization: 'Bearer ' + token }
  await request.post('/api/stops', { headers, data: { name: 'Browser origin' } })
  await request.post('/api/stops', { headers, data: { name: 'Browser destination' } })
  const stops = await (await request.get('/api/stops', { headers })).json()
  const origin = stops.find((s: { name: string }) => s.name === 'Browser origin').id
  const destination = stops.find((s: { name: string }) => s.name === 'Browser destination').id
  const route = await (await request.post('/api/routes', { headers, data: { name: 'Browser route', originId: origin, destinationId: destination } })).json()
  const vehicle = await (await request.post('/api/vehicles', { headers, data: { name: 'Browser vehicle', capacity: 12 } })).json()
  const date = new Date(Date.now() + 86400000).toISOString().slice(0, 10)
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

  const trips = await (await request.get('/api/trips?from=' + Math.floor(Date.now() / 1000), { headers })).json()
  const trip = trips.find((t: { originId: string; destinationId: string }) => t.originId === origin && t.destinationId === destination).id
  const inspectors = await (await request.get('/api/inspectors', { headers })).json()
  const inspector = inspectors.find((a: { username: string }) => a.username === 'inspector').id
  await request.post('/api/assignments', { headers, data: { inspectorId: inspector, tripId: trip } })
  async function signOut() {
    await Promise.all([page.waitForResponse(r => r.url().endsWith('/api/logout')), page.getByRole('button', { name: 'Sign out' }).click()])
  }
  await signOut()
  await signIn(page, 'passenger')
  await page.getByRole('button', { name: 'Journey planner' }).click()
  await page.getByRole('combobox', { name: 'From', exact: true }).selectOption(origin)
  await page.getByRole('combobox', { name: 'To', exact: true }).selectOption(destination)
  await page.getByRole('button', { name: 'Find earliest arrival' }).click()
  await page.getByRole('button', { name: 'Book', exact: true }).click()
  await expect(page.getByLabel('Trip', { exact: true })).toHaveValue(trip)
  await page.getByRole('button', { name: 'Reserve', exact: true }).click()
  await expect(page.getByText('CONFIRMED')).toBeVisible()
  const bookingRow = page.locator('.row').filter({ hasText: trip }).filter({ has: page.getByRole('button', { name: 'Get ticket' }) })
  await expect(bookingRow).toHaveCount(1)
  await bookingRow.getByRole('button', { name: 'Get ticket' }).click()
  await expect(page.getByLabel('Short-lived ticket code')).toBeVisible()
  const code = await page.getByLabel('Short-lived ticket code').inputValue()
  await signOut()
  await signIn(page, 'inspector')
  await page.getByRole('button', { name: 'Check in' }).click()
  await page.getByLabel('Trip ID').fill(trip)
  await page.getByLabel('Ticket code').fill(code)
  await page.getByRole('button', { name: 'Check in', exact: true }).last().click()
  await expect(page.getByText('Ticket accepted')).toBeVisible()
})

test('a cancelled booking can be replanned and confirmed without reserving in advance', async ({ page, request }) => {
  const login = async (username: string) => (await (await request.post('/api/login', {
    data: { username, password: 'synthetic-browser-password' }
  })).json()).token as string
  const dispatcher = { Authorization: 'Bearer ' + await login('dispatcher') }
  const passenger = { Authorization: 'Bearer ' + await login('passenger') }
  for (const name of ['Rebook origin', 'Rebook destination']) await request.post('/api/stops', { headers: dispatcher, data: { name } })
  const stops = await (await request.get('/api/stops', { headers: dispatcher })).json()
  const origin = stops.find((s: {name: string}) => s.name === 'Rebook origin').id
  const destination = stops.find((s: {name: string}) => s.name === 'Rebook destination').id
  const now = Math.floor(Date.now()/1000)
  for (const [vehicle, offset] of [['Rebook original', 3600], ['Rebook replacement', 90000]] as const) {
    await request.post('/api/trips', { headers: dispatcher, data: {
      originId: origin, destinationId: destination, departure: now+offset, arrival: now+offset+600, capacity: 2, vehicle
    } })
  }
  const trips = await (await request.get('/api/trips?from=' + now, { headers: dispatcher })).json()
  const original = trips.find((t: {vehicle: string}) => t.vehicle === 'Rebook original').id
  const replacement = trips.find((t: {vehicle: string}) => t.vehicle === 'Rebook replacement').id
  await request.post('/api/bookings', { headers: passenger, data: { tripId: original, seat: 1, requestKey: 'browser-rebook-original' } })
  await request.post('/api/trips/' + original + '/cancel', { headers: dispatcher, data: { reason: 'Private note', category: 'WEATHER' } })
  await page.goto('/')
  await signIn(page, 'passenger')
  await page.getByRole('button', { name: 'My bookings' }).click()
  const preview = { cancelledTripId: original, serviceStart: now + 3600, serviceEnd: now + 90001,
    candidateTripIds: [replacement], extraTripId: null }
  expect((await request.post('/api/insights/disruption-preview', { headers: passenger, data: preview })).status()).toBe(403)
  const estimate = await (await request.post('/api/insights/disruption-preview', { headers: dispatcher, data: preview })).json()
  expect(estimate.affected).toBe(1)
  expect(estimate.current.covered).toBe(1)
  await page.getByRole('button', { name: 'Ask assistant' }).click()
  await expect(page.getByText('Review the replacement and confirm each seat in My bookings.')).toBeVisible()
  const available = await (await request.get('/api/trips/' + replacement + '/availability', { headers: passenger })).json()
  expect(available.availableSeats).toBe(2)
  await page.getByRole('button', { name: 'Start replacement' }).first().click()
  await page.getByRole('button', { name: 'Confirm segment' }).click()
  const progress = page.locator('section').filter({ has: page.getByRole('heading', { name: 'Replacement progress' }) })
  await expect(progress.getByText('CONFIRMED · Seat 1')).toBeVisible()
  const bookings = await (await request.get('/api/bookings', { headers: passenger })).json()
  expect(bookings.some((b: {tripId: string; state: string}) => b.tripId === replacement && b.state === 'CONFIRMED')).toBeTruthy()
  await progress.getByRole('button', { name: 'Close replacement' }).click()
  await expect(progress).toHaveCount(0)
})

test('multi-leg replacement resumes after reload and a capacity race', async ({ page, request }) => {
  async function login(username: string) {
    return (await (await request.post('/api/login', { data: { username, password: 'synthetic-browser-password' } })).json()).token as string
  }
  const dispatcher = { Authorization: 'Bearer ' + await login('dispatcher') }
  const passenger = { Authorization: 'Bearer ' + await login('passenger') }
  const suffix = crypto.randomUUID()
  const names = ['Origin', 'Transfer', 'Destination'].map(n => n + ' ' + suffix)
  for (const name of names) await request.post('/api/stops', { headers: dispatcher, data: { name } })
  const stops = await (await request.get('/api/stops', { headers: dispatcher })).json()
  const [a,b,c] = names.map(name => stops.find((s: {name: string}) => s.name === name).id)
  const now = Math.floor(Date.now()/1000) + 3600
  const vehicles = ['Original','First','Second','Later'].map(n => n + suffix)
  for (const [i, from, to, offset] of [[0,a,c,0],[1,a,b,900],[2,b,c,1800],[3,b,c,2700]] as const) {
    await request.post('/api/trips', { headers: dispatcher, data: {
      originId: from, destinationId: to, departure: now+offset, arrival: now+offset+600,
      capacity: 1, vehicle: vehicles[i]
    } })
  }
  const trips = await (await request.get('/api/trips?from=' + (now-3601), { headers: dispatcher })).json()
  const [original, first, second, later] = vehicles.map(v => trips.find((t: {vehicle: string}) => t.vehicle === v).id)
  await request.post('/api/bookings', { headers: passenger, data: { tripId: original, seat: 1, requestKey: suffix } })
  await request.post('/api/trips/' + original + '/cancel', { headers: dispatcher, data: { reason: 'Synthetic' } })
  await page.goto('/')
  await signIn(page, 'passenger')
  await page.getByRole('button', { name: 'My bookings' }).click()
  await page.locator('.row').filter({ hasText: original }).getByRole('button', { name: 'Find replacement' }).click()
  await page.getByRole('button', { name: 'Start replacement' }).click()
  await page.getByRole('button', { name: 'Confirm segment' }).click()
  const progress = page.locator('section').filter({ has: page.getByRole('heading', { name: 'Replacement progress' }) }).filter({ hasText: first })
  await expect(progress.getByText('CONFIRMED · Seat 1')).toBeVisible()
  await request.post('/api/bookings', { headers: passenger, data: { tripId: second, seat: 1, requestKey: suffix + '-race' } })
  await page.reload()
  await signIn(page, 'passenger')
  await page.getByRole('button', { name: 'My bookings' }).click()
  await expect(progress.getByText('CONFIRMED · Seat 1')).toBeVisible()
  await expect(progress.getByText('No seats available')).toBeVisible()
  await expect(progress.getByRole('button', { name: 'Confirm segment' })).toBeDisabled()
  await progress.getByRole('button', { name: 'Replan remaining' }).click()
  await page.getByRole('button', { name: 'Update remaining' }).click()
  await expect(progress.getByText('CONFIRMED · Seat 1')).toBeVisible()
  await expect(progress.getByText(later)).toBeVisible()
  await progress.getByRole('button', { name: 'Confirm segment' }).click()
  await expect(progress.getByText('CONFIRMED · Seat 1')).toHaveCount(2)
  await progress.getByRole('button', { name: 'Close replacement' }).click()
  await expect(progress).toHaveCount(0)
  const bookings = await (await request.get('/api/bookings', { headers: passenger })).json()
  expect(bookings.some((v: {tripId: string; state: string}) => v.tripId === first && v.state === 'CONFIRMED')).toBeTruthy()
  expect(bookings.some((v: {tripId: string; state: string}) => v.tripId === later && v.state === 'CONFIRMED')).toBeTruthy()
})

for (const [language, prompt] of [
  ['en', 'Tomorrow morning'],
  ['zh-CN', '明天早上'],
  ['ja', '明日の朝']
] as const) {
  test(`clarify a goal and hand off to booking in ${language}`, async ({ page, request }) => {
    const login = await request.post('/api/login', {
      data: { username: 'dispatcher', password: 'synthetic-browser-password' }
    })
    const headers = { Authorization: 'Bearer ' + (await login.json()).token }
    const suffix = crypto.randomUUID()
    const names = ['Goal origin ' + suffix, 'Goal destination ' + suffix]
    for (const name of names) await request.post('/api/stops', { headers, data: { name } })
    const stops = await (await request.get('/api/stops', { headers })).json()
    const [originId, destinationId] = names.map(name => stops.find((s: {name: string}) => s.name === name).id)
    const now = Math.floor(Date.now() / 1000)
    await request.post('/api/trips', { headers, data: {
      originId, destinationId, departure: now + 1800, arrival: now + 2400, capacity: 3, vehicle: 'Goal ' + suffix
    } })
    await page.goto('/')
    await signIn(page, 'passenger')
    await page.getByLabel('Language').selectOption(language)
    await page.getByRole('button', { name: /^(Assistant|助手|アシスタント)$/ }).click()
    const form = page.locator('form').filter({ has: page.locator('input[placeholder="Ask about a stop"]') })
    await form.locator('input[placeholder="Ask about a stop"]').fill(prompt)
    const ask = async () => {
      const response = page.waitForResponse(r => r.url().endsWith('/api/assistant') && r.request().method() === 'POST')
      await form.getByRole('button').click()
      return (await response).json()
    }
    expect((await ask()).resolution.intent).toBe('clarify')
    await form.locator('input[type="checkbox"]').first().check()
    await form.locator('select').nth(0).selectOption(originId)
    await form.locator('select').nth(1).selectOption(destinationId)
    const local = await page.evaluate(() => {
      const format = (minutes: number) => {
        const d = new Date(Date.now() + minutes * 60000)
        const pad = (n: number) => String(n).padStart(2, '0')
        return `${d.getFullYear()}-${pad(d.getMonth()+1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
      }
      return [format(5), format(90)]
    })
    await form.locator('input[type="datetime-local"]').nth(0).fill(local[0]!)
    await form.locator('input[type="datetime-local"]').nth(1).fill(local[1]!)
    const answer = await ask()
    expect(answer.resolution.intent).toBe('journey')
    expect(answer.resolution.arriveBy).toBeTruthy()
    expect(answer.recommendations[0].legs[0].tripId).toBeTruthy()
    await page.getByRole('button', { name: /^(Continue to booking|继续预约|予約に進む)$/ }).first().click()
    await expect(page.getByRole('heading', { name: /^(My bookings|我的预约|予約一覧)$/ })).toBeVisible()
  })
}
