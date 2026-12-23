<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import ServiceEditor from './ServiceEditor.vue'
import { translate, type Language } from './i18n'
import { Api, ApiError, StaleSessionError, displayTime, epoch, type Account, type Stop, type Trip, type Booking, type Journey, type JourneyOption, type Notice, type Observation, type Answer, type Grant, type TripStatus, type Disruption, type Draft, type TripCursor, type TripPage } from './api'

const api = new Api()
const language = ref<Language>('en')
const t = (key: string) => translate(language.value, key)
const account = ref<Account | null>(null)
const username = ref('')
const password = ref('')
const error = ref('')
const busy = ref(false)
api.onUnauthorized = () => {
  clearSession()
  error.value = 'Session expired. Please sign in again.'
}

const tab = ref('Overview')
const stops = ref<Stop[]>([])
const trips = ref<Trip[]>([])
const tripFrom = ref(0)
const tripCursor = ref<TripCursor | null>(null)
const bookings = ref<Booking[]>([])
const drafts = ref<Draft[]>([])
const draftSeats = ref<Record<string, number[]>>({})
const draftSelection = ref<Record<string, number>>({})
const disruptions = ref<Record<string, Disruption>>({})
const rebooking = ref('')
const draftReplanning = ref('')
const rebookMessage = ref('')
const notices = ref<Notice[]>([])
const observations = ref<Observation[]>([])
const journey = ref<Journey | null>(null)
const journeyOptions = ref<JourneyOption[]>([])
const selectedObjective = ref('EARLIEST_ARRIVAL')
const answer = ref<Answer | null>(null)
const checkedSeats = ref<Record<string, string>>({})
const ticket = ref('')
const origin = ref('')
const destination = ref('')
const departure = ref('')
const question = ref('')
const confirmJourney = ref(false)
const assistantOrigin = ref('')
const assistantDestination = ref('')
const assistantDeparture = ref('')
const assistantArriveBy = ref('')
const assistantZone = ref(Intl.DateTimeFormat().resolvedOptions().timeZone)
const assistantBooking = ref('')
const external = ref(false)
const seat = ref(1)
const selectedTrip = ref('')
const noticeBody = ref('')
const stopName = ref('')
const vehicle = ref('')
const capacity = ref(20)
const newDeparture = ref('')
const newArrival = ref('')
const code = ref('')
const boardSuccess = ref(false)
const observerName = ref('')
const observerId = ref('')
const grants = ref<Grant[]>([])
const incidents = ref<{ id: string; tripId: string; category: string; state: string }[]>([])
const incidentTrip = ref('')
const incidentCategory = ref('SERVICE_ISSUE')
let incidentKey = ''
let incidentSignature = ''
const inspectors = ref<Account[]>([])
const tripStatus = ref<TripStatus | null>(null)
const newUsername = ref('')
const newPassword = ref('')
const newRole = ref('PASSENGER')
const accounts = ref<(Account & { enabled: boolean })[]>([])
const resetPassword = ref('')
const resetAccount = ref('')
let pendingBooking: { tripId: string; seat: number; requestKey: string } | null = null
const inspectorId = ref('')
const delay = ref(0)
const progress = ref(0.25)
const stopLatitude = ref<number | null>(null)
const stopLongitude = ref<number | null>(null)
const rerouteDestination = ref('')
const rerouteArrival = ref('')
const previewOriginal = ref('')
const previewDate = ref(new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10))
const previewCandidates = ref('')
const previewExtra = ref('')
type PreviewScenario = { covered: number; remaining: number; allocations: { tripId: string; seats: number }[] }
const previewResult = ref<{ affected: number; current: PreviewScenario; withExtra: PreviewScenario } | null>(null)
const cancelReason = ref('')
const cancelCategory = ref('OTHER')
const availability = ref('')
const availableSeats = ref<number[]>([])
const cancellations = ref<Record<string, string>>({})
watch(selectedTrip, async id => {
  availability.value = ''; availableSeats.value = []
  if (!id) return
  try {
    const result = await api.request<{state: string; availableSeats: number; seats: number[]}>('/trips/' + id + '/availability')
    if (selectedTrip.value === id) {
      availability.value = result.state + ' · ' + result.availableSeats
      availableSeats.value = result.seats
      if (result.seats.length) seat.value = result.seats[0]
    }
  } catch { /* The reservation endpoint remains authoritative. */ }
})
const bookingTrips = computed(() => {
  const byId = new Map(trips.value.map(t => [t.id, t]))
  for (const leg of journey.value?.legs ?? []) {
    if (leg.tripId && !byId.has(leg.tripId)) byId.set(leg.tripId, {
      id: leg.tripId, originId: leg.origin, destinationId: leg.destination,
      departure: leg.departure, arrival: leg.arrival, capacity: 0, vehicle: ''
    })
  }
  return [...byId.values()]
})
const mappedStops = computed(() => stops.value.filter(s => s.latitude !== null && s.longitude !== null))
function point(latitude: number, longitude: number) {
  const points = mappedStops.value
  if (!points.length) return { x: 150, y: 60 }
  const xs = points.map(p => p.longitude as number), ys = points.map(p => p.latitude as number)
  const minX = Math.min(...xs), maxX = Math.max(...xs), minY = Math.min(...ys), maxY = Math.max(...ys)
  return { x: 25 + 250 * (longitude - minX) / (maxX - minX || 1),
    y: 100 - 80 * (latitude - minY) / (maxY - minY || 1) }
}
const mapPoints = computed(() => mappedStops.value.map(s => ({ ...s, ...point(s.latitude!, s.longitude!) })))
const vehiclePoint = computed(() => tripStatus.value?.latitude != null && tripStatus.value.longitude != null
  ? point(tripStatus.value.latitude, tripStatus.value.longitude) : null)
const selectedMapTrip = computed(() => trips.value.find(t => t.id === tripStatus.value?.tripId))
const schematicPoints = computed(() => {
  const stopsWithPosition = mappedStops.value
  if (!stopsWithPosition.length) return []
  const xs = stopsWithPosition.map(s => s.longitude as number)
  const ys = stopsWithPosition.map(s => s.latitude as number)
  const minX = Math.min(...xs), maxX = Math.max(...xs), minY = Math.min(...ys), maxY = Math.max(...ys)
  return stopsWithPosition.map(s => ({
    ...s,
    x: maxX === minX ? 280 : 65 + 430 * ((s.longitude as number) - minX) / (maxX - minX),
    y: maxY === minY ? 115 : 175 - 115 * ((s.latitude as number) - minY) / (maxY - minY)
  }))
})
const schematicLinks = computed(() => trips.value.flatMap(t => {
  const from = schematicPoints.value.find(p => p.id === t.originId)
  const to = schematicPoints.value.find(p => p.id === t.destinationId)
  return from && to ? [{ id: t.id, from, to }] : []
}))
const tabs = computed(() => {
  const common = ['Overview', 'Journey planner', 'Assistant']
  if (account.value?.role === 'PASSENGER') return [...common, 'My bookings']
  if (account.value?.role === 'DISPATCHER') return [...common, 'Operations']
  if (account.value?.role === 'INSPECTOR') return [...common, 'Check in']
  return [...common, 'Shared journeys']
})
const stopLabel = (id: string) => stops.value.find(stop => stop.id === id)?.name ?? id

function clearSession() {
  api.token = ''; account.value = null; tab.value = 'Overview'; ticket.value = ''
  username.value = ''; password.value = ''; question.value = ''; external.value = false
  assistantBooking.value = ''; confirmJourney.value = false; assistantOrigin.value = ''; assistantDestination.value = ''; assistantDeparture.value = ''; assistantArriveBy.value = ''
  code.value = ''; boardSuccess.value = false; newPassword.value = ''; newUsername.value = ''
  observerName.value = ''; observerId.value = ''; noticeBody.value = ''; incidentTrip.value = ''
  incidentKey = ''; incidentSignature = ''; pendingBooking = null
  bookings.value = []; drafts.value = []; draftSeats.value = {}; draftSelection.value = {}; draftReplanning.value = ''; disruptions.value = {}; rebooking.value = ''; rebookMessage.value = ''; observations.value = []; incidents.value = []; grants.value = []
  inspectors.value = []; accounts.value = []; resetPassword.value = ''; resetAccount.value = ''
  tripStatus.value = null; journey.value = null; journeyOptions.value = []; answer.value = null; checkedSeats.value = {}
  selectedTrip.value = ''; origin.value = ''; destination.value = ''; departure.value = ''; seat.value = 1
  rerouteDestination.value = ''; rerouteArrival.value = ''; newPassword.value = ''; cancelReason.value = ''; availability.value = ''
  stopName.value = ''; vehicle.value = ''; newDeparture.value = ''; newArrival.value = ''
}

async function run(action: () => Promise<void>) {
  if (busy.value) return
  error.value = ''
  busy.value = true
  try { await action() } catch (e) {
    if (e instanceof StaleSessionError) return
    if (e instanceof ApiError && e.status === 401 && api.token) {
      clearSession()
      error.value = 'Session expired. Please sign in again.'
    } else error.value = e instanceof Error ? e.message : 'Request failed'
  }
  finally { busy.value = false }
}
async function refresh() {
  const from = epoch()
  const [s, page, n] = await Promise.all([
    api.request<Stop[]>('/stops'), api.request<TripPage>('/trips/page?from=' + from), api.request<Notice[]>('/notices')
  ])
  stops.value = s; trips.value = page.items; notices.value = n
  tripFrom.value = from; tripCursor.value = page.next
  const cancelled = await api.request<{tripId: string; reason: string}[]>('/trip-cancellations')
  cancellations.value = Object.fromEntries(cancelled.map(c => [c.tripId, c.reason]))
  origin.value ||= page.items[0]?.originId ?? s[0]?.id ?? ''
  destination.value ||= page.items[0]?.destinationId ?? s[1]?.id ?? ''
  if (account.value?.role === 'PASSENGER') {
    bookings.value = await api.request<Booking[]>('/bookings')
    drafts.value = await api.request<Draft[]>('/replacement-drafts')
    draftSeats.value = {}
    for (const draft of drafts.value) {
      const leg = draft.legs.find(l => !l.bookingId)
      if (!leg) continue
      const key = draft.id + ':' + leg.position
      const availability = await api.request<{seats: number[]}>('/trips/' + leg.tripId + '/availability')
      draftSeats.value[key] = availability.seats
      if (!availability.seats.includes(draftSelection.value[key])) draftSelection.value[key] = availability.seats[0]
    }
    const interrupted = await api.request<Disruption[]>('/bookings/disruptions')
    disruptions.value = Object.fromEntries(interrupted.map(d => [d.bookingId, d]))
    grants.value = await api.request<Grant[]>('/grants')
  }
  if (['PASSENGER', 'DISPATCHER'].includes(account.value?.role ?? '')) incidents.value = await api.request('/incidents')
  if (account.value?.role === 'DISPATCHER') {
    inspectors.value = await api.request<Account[]>('/inspectors')
    accounts.value = await api.request('/accounts')
  }
  if (account.value?.role === 'OBSERVER') observations.value = await api.request<Observation[]>('/observations')
}
async function loadMoreTrips() {
  const cursor = tripCursor.value
  if (!cursor) return
  await run(async () => {
    const query = new URLSearchParams({ from: String(tripFrom.value), afterDeparture: String(cursor.departure), afterId: cursor.id })
    const page = await api.request<TripPage>('/trips/page?' + query)
    const seen = new Set(trips.value.map(t => t.id))
    trips.value.push(...page.items.filter(t => !seen.has(t.id)))
    tripCursor.value = page.next
  })
}
async function login() {
  await run(async () => {
    const result = await api.request<{ token: string; account: Account }>('/login', 'POST', { username: username.value, password: password.value })
    api.token = result.token
    account.value = result.account
    password.value = ''
    await refresh()
  })
}
async function logout() {
  await run(async () => {
    try { await api.request('/logout', 'POST') }
    finally { clearSession() }
  })
}
async function plan() {
  await run(async () => {
    rebooking.value = ''; draftReplanning.value = ''; rebookMessage.value = ''
    const time = departure.value ? Math.floor(new Date(departure.value).getTime() / 1000) : epoch()
    journey.value = null
    journeyOptions.value = []
    journeyOptions.value = await api.request<JourneyOption[]>(`/journeys/options?origin=${encodeURIComponent(origin.value)}&destination=${encodeURIComponent(destination.value)}&departure=${time}`)
    selectedObjective.value = 'EARLIEST_ARRIVAL'
    journey.value = journeyOptions.value[0]?.journey ?? null
  })
}
async function replan(booking: string) {
  await run(async () => {
    const disruption = disruptions.value[booking]
    if (!disruption) return
    rebooking.value = booking
    draftReplanning.value = ''
    rebookMessage.value = ''
    journey.value = null; journeyOptions.value = []
    origin.value = disruption.originId; destination.value = disruption.destinationId
    departure.value = ''; tab.value = 'Journey planner'
    const options = await api.request<JourneyOption[]>('/bookings/' + encodeURIComponent(booking) + '/alternatives')
    journeyOptions.value = options
    selectedObjective.value = 'EARLIEST_ARRIVAL'
    journey.value = options[0]?.journey ?? null
    if (!options.length) rebookMessage.value = 'No available alternative'
  })
}
async function checkSeats(id: string) {
  await run(async () => {
    const result = await api.request<{state: string; availableSeats: number}>('/trips/' + id + '/availability')
    checkedSeats.value[id] = result.state + ' · ' + result.availableSeats
  })
}
async function askRebook(booking: string) {
  await run(async () => {
    assistantBooking.value = booking
    answer.value = await api.request<Answer>('/assistant', 'POST', {
      question: 'Find replacement', bookingId: booking, language: language.value, allowExternal: false
    })
    tab.value = 'Assistant'
  })
}
function publicCategory(category: string) {
  return t(({ VEHICLE: 'Vehicle unavailable', WEATHER: 'Weather disruption', OPERATIONS: 'Operational disruption' } as Record<string, string>)[category] ?? 'Service disruption')
}
function selectJourney(option: JourneyOption) {
  selectedObjective.value = option.objective
  journey.value = option.journey
}
async function startDraft() {
  if (!rebooking.value || !journey.value) return
  const tripIds = journey.value.legs.flatMap(l => l.tripId ? [l.tripId] : [])
  await run(async () => {
    const path = draftReplanning.value ? '/replacement-drafts/' + draftReplanning.value + '/replan' :
      '/bookings/' + encodeURIComponent(rebooking.value) + '/replacement-drafts'
    await api.request(path, 'POST', { tripIds })
    rebooking.value = ''; draftReplanning.value = ''; rebookMessage.value = ''
    await refresh(); tab.value = 'My bookings'
  })
}
async function replanRemaining(draft: Draft) {
  await run(async () => {
    const result = await api.request<{origin: string; destination: string; options: JourneyOption[]}>(
      '/replacement-drafts/' + draft.id + '/remaining')
    rebooking.value = draft.originalBookingId
    draftReplanning.value = draft.id
    origin.value = result.origin; destination.value = result.destination
    departure.value = ''; journeyOptions.value = result.options
    selectedObjective.value = 'EARLIEST_ARRIVAL'
    journey.value = result.options[0]?.journey ?? null
    rebookMessage.value = result.options.length ? '' : 'No available alternative'
    tab.value = 'Journey planner'
  })
}
async function confirmDraft(draft: Draft, position: number) {
  await run(async () => {
    const key = draft.id + ':' + position
    try {
      await api.request('/replacement-drafts/' + draft.id + '/legs/' + position + '/confirm', 'POST', { tripId: draft.legs.find(l => l.position === position)?.tripId, seat: draftSelection.value[key] })
    } catch (error) {
      await refresh()
      throw error
    }
    await refresh()
  })
}
async function closeDraft(id: string) {
  await run(async () => { await api.request('/replacement-drafts/' + id + '/close', 'POST'); await refresh() })
}
async function book() {
  await run(async () => {
    if (!pendingBooking || pendingBooking.tripId !== selectedTrip.value || pendingBooking.seat !== seat.value) {
      pendingBooking = { tripId: selectedTrip.value, seat: seat.value, requestKey: crypto.randomUUID() }
    }
    await api.request('/bookings', 'POST', pendingBooking)
    pendingBooking = null
    rebooking.value = ''; rebookMessage.value = ''
    await refresh(); tab.value = 'My bookings'
  })
}
async function showStatus(id: string) {
  await run(async () => { tripStatus.value = null; tripStatus.value = await api.request<TripStatus>('/trips/' + id + '/status') })
}
async function revoke(id: string) {
  await run(async () => { await api.request('/grants/' + id, 'DELETE'); await refresh() })
}
async function reportIncident() {
  await run(async () => {
    const signature = incidentTrip.value + ':' + incidentCategory.value
    if (!incidentKey || incidentSignature !== signature) {
      incidentKey = crypto.randomUUID(); incidentSignature = signature
    }
    await api.request('/incidents', 'POST', { tripId: incidentTrip.value, category: incidentCategory.value, requestKey: incidentKey })
    incidentKey = ''; await refresh()
  })
}
async function acknowledge(id: string) {
  await run(async () => { await api.request('/incidents/' + id + '/acknowledge', 'POST'); await refresh() })
}
async function createAccount() {
  await run(async () => {
    await api.request('/accounts', 'POST', { username: newUsername.value, password: newPassword.value, role: newRole.value })
    newPassword.value = ''; newUsername.value = ''; await refresh()
  })
}
async function manageAccount(id: string, action: 'disable' | 'reset-password') {
  await run(async () => {
    await api.request('/accounts/' + id + '/' + action, 'POST',
      action === 'reset-password' ? { password: resetPassword.value } : {})
    resetPassword.value = ''; resetAccount.value = ''
    if (action === 'reset-password' && id === account.value?.id) {
      clearSession()
      error.value = 'Password reset. Please sign in again.'
    } else await refresh()
  })
}
async function board() {
  await run(async () => {
    boardSuccess.value = false
    await api.request('/board', 'POST', { tripId: selectedTrip.value, code: code.value })
    code.value = ''; boardSuccess.value = true
  })
}
async function issue(id: string) {
  await run(async () => { ticket.value = (await api.request<{ code: string }>('/bookings/' + id + '/ticket', 'POST')).code })
}
async function cancel(id: string) {
  await run(async () => { await api.request('/bookings/' + id, 'DELETE'); ticket.value = ''; await refresh() })
}
async function ask() {
  const allowExternal = external.value
  assistantBooking.value = ''
  external.value = false
  await run(async () => { answer.value = await api.request<Answer>('/assistant', 'POST', {
    question: question.value, allowExternal, language: language.value,
    zone: confirmJourney.value && (assistantDeparture.value || assistantArriveBy.value) ? Intl.DateTimeFormat().resolvedOptions().timeZone : assistantZone.value,
    ...(confirmJourney.value ? { originId: assistantOrigin.value, destinationId: assistantDestination.value,
      ...(assistantDeparture.value ? { departure: Math.floor(new Date(assistantDeparture.value).getTime()/1000) } : {}),
      ...(assistantArriveBy.value ? { arriveBy: Math.floor(new Date(assistantArriveBy.value).getTime()/1000) } : {}) } : {})
  }) })
}
async function continueRecommendation(option: { legs: { tripId: string | null; origin: string; destination: string; departure: number; arrival: number }[]; arrival: number }) {
  const legs = option.legs
  if (!legs.some(leg => leg.tripId)) return
  await run(async () => {
    if (assistantBooking.value) {
      await api.request('/bookings/' + encodeURIComponent(assistantBooking.value) + '/replacement-drafts', 'POST',
        { tripIds: legs.flatMap(leg => leg.tripId ? [leg.tripId] : []) })
      await refresh()
      tab.value = 'My bookings'
    } else {
      journey.value = { arrival: option.arrival, legs }
      rebooking.value = ''
      selectedTrip.value = legs.find(leg => leg.tripId)?.tripId ?? ''
      tab.value = 'My bookings'
    }
  })
}
async function previewDisruption() {
  const start = new Date(previewDate.value + 'T00:00:00')
  if (!previewOriginal.value.trim() || !Number.isFinite(start.getTime())) return
  const end = new Date(start)
  end.setDate(end.getDate() + 1)
  previewResult.value = null
  await run(async () => {
    previewResult.value = await api.request('/insights/disruption-preview', 'POST', {
      cancelledTripId: previewOriginal.value.trim(), serviceStart: Math.floor(start.getTime() / 1000),
      serviceEnd: Math.floor(end.getTime() / 1000),
      candidateTripIds: previewCandidates.value.split(',').map(s => s.trim()).filter(Boolean),
      extraTripId: previewExtra.value.trim() || null
    })
  })
}
async function post(path: string, body: unknown) {
  await run(async () => { await api.request(path, 'POST', body); await refresh() })
}
function createTrip() {
  return post('/trips', {
    originId: origin.value, destinationId: destination.value,
    departure: Math.floor(new Date(newDeparture.value).getTime() / 1000),
    arrival: Math.floor(new Date(newArrival.value).getTime() / 1000),
    capacity: capacity.value, vehicle: vehicle.value
  })
}
onMounted(() => { error.value = '' })
</script>

<template>
  <div class="shell">
    <header class="top">
      <div class="brand"><span class="mark">S</span><div><strong>Campus Shuttle</strong><small>Transit workspace</small></div></div>
      <select v-model="language" aria-label="Language"><option value="en">English</option><option value="zh-CN">中文</option><option value="ja">日本語</option></select>
      <div v-if="account" class="identity"><span>{{ account.username }} · {{ account.role.toLowerCase() }}</span><button class="ghost" @click="logout">{{ t('Sign out') }}</button></div>
    </header>
    <main v-if="!account" class="login-layout">
      <section class="intro">
        <div class="eyebrow">Campus transit</div>
        <h1>Every journey,<br>in one place.</h1>
        <p>Plan a trip, manage shuttle service and check in with a secure ticket.</p>
      </section>
      <form class="card login" @submit.prevent="login">
        <h2>{{ t('Sign in') }}</h2>
        <label>{{ t('Username') }}<input v-model="username" autocomplete="username" required maxlength="80"></label>
        <label>{{ t('Password') }}<input v-model="password" type="password" autocomplete="current-password" required maxlength="128"></label>
        <p v-if="error" class="error" role="alert">{{ error }}</p>
        <button :disabled="busy">{{ t('Continue') }}</button>
      </form>
    </main>
    <template v-else>
      <nav class="nav" aria-label="Workspace">
        <button v-for="item in tabs" :key="item" :class="{ active: tab === item }" @click="tab = item; error = ''">{{ t(item) }}</button>
      </nav>
      <main class="content">
        <div class="eyebrow">Transit workspace</div>
        <h1>{{ t(tab) }}</h1>
        <p v-if="error" class="error" role="alert">{{ error }}</p>
        <button v-if="tripCursor && ['Overview', 'My bookings', 'Operations'].includes(tab)" class="secondary"
          :disabled="busy" @click="loadMoreTrips">{{ busy ? t('Loading') : t('Load more trips') }}</button>
        <template v-if="tab === 'Overview'">
          <div class="grid">
            <section class="card"><span class="metric">{{ trips.length }}{{ tripCursor ? ' +' : '' }}</span><h2>Upcoming trips</h2></section>
            <section class="card"><span class="metric">{{ stops.length }}</span><h2>Stops</h2></section>
            <section class="card"><span class="metric">{{ notices.length }}</span><h2>Service notices</h2></section>
          </div>
          <div class="overview-split">
          <section class="card"><h2>Service timetable</h2>
            <div v-for="trip in trips" :key="trip.id" class="row">
              <div><strong>{{ stopLabel(trip.originId) }} → {{ stopLabel(trip.destinationId) }}</strong><small>{{ trip.vehicle }} · {{ displayTime(trip.departure) }}</small></div>
              <div class="actions">
                <button v-if="account.role === 'PASSENGER' || account.role === 'DISPATCHER'" class="secondary" @click="showStatus(trip.id)">Status</button>
                <button v-if="account.role === 'PASSENGER'" class="secondary" @click="selectedTrip = trip.id; tab = 'My bookings'">Book</button>
              </div>
            </div>
            <p v-if="!trips.length">No upcoming trips.</p>
            <p v-if="tripStatus">Predicted arrival {{ displayTime(tripStatus.predictedArrival) }} · {{ tripStatus.stale ? 'Scheduled fallback' : 'Recent observation' }}</p>
            <svg v-if="vehiclePoint && selectedMapTrip" viewBox="0 0 300 125" role="img" aria-label="Schematic of simulated vehicle position" class="position-map">
              <rect width="300" height="125" rx="10" fill="#e3f0ed" />
              <line v-for="(p, i) in mapPoints.filter(p => p.id === selectedMapTrip?.originId)" :key="i"
                :x1="p.x" :y1="p.y" :x2="mapPoints.find(d => d.id === selectedMapTrip?.destinationId)?.x" :y2="mapPoints.find(d => d.id === selectedMapTrip?.destinationId)?.y"
                stroke="#096b68" stroke-width="3" />
              <g v-for="p in mapPoints" :key="p.id"><circle :cx="p.x" :cy="p.y" r="4" fill="#16343e" /><title>{{ p.name }}</title></g>
              <circle :cx="vehiclePoint.x" :cy="vehiclePoint.y" r="6" fill="#ef9a42" stroke="white" stroke-width="2" />
            </svg>
          </section>
          <section class="card network-card"><h2>Service network</h2>
            <p class="muted">Schematic of published stops and upcoming trips</p>
            <svg v-if="schematicPoints.length" viewBox="0 0 560 225" role="img" aria-label="Schematic of the service network" class="network-map">
              <defs><pattern id="network-grid" width="24" height="24" patternUnits="userSpaceOnUse"><path d="M24 0H0V24" fill="none" stroke="#d1e2dd" stroke-width="1"/></pattern></defs>
              <rect width="560" height="225" rx="14" fill="#e8f2ee"/>
              <rect width="560" height="225" rx="14" fill="url(#network-grid)"/>
              <line v-for="link in schematicLinks" :key="link.id" :x1="link.from.x" :y1="link.from.y" :x2="link.to.x" :y2="link.to.y"
                stroke="#087c76" stroke-width="5" stroke-linecap="round" opacity=".8"/>
              <g v-for="stop in schematicPoints" :key="stop.id">
                <circle :cx="stop.x" :cy="stop.y" r="8" fill="white" stroke="#087c76" stroke-width="4"/>
                <text :x="stop.x" :y="stop.y - 15" text-anchor="middle" font-size="14" font-weight="650" fill="#17343e"
                  stroke="#e8f2ee" stroke-width="4" paint-order="stroke">{{ stop.name }}</text>
              </g>
            </svg>
            <p v-else>No mapped stops are available.</p>
          </section>
          </div>
          <section class="card"><h2>Notices</h2><p v-for="notice in notices" :key="notice.id">{{ notice.body }}</p></section>
        </template>
        <section v-if="tab === 'Journey planner'" class="card">
          <p v-if="rebooking" role="status">{{ t('Your original ticket is invalid. Confirm each new seat separately.') }} {{ rebookMessage ? t(rebookMessage) : '' }}</p>
          <form @submit.prevent="plan">
            <div class="fields">
              <label>{{ t('From') }}<select v-model="origin"><option v-for="stop in stops" :key="stop.id" :value="stop.id">{{ stop.name }}</option></select></label>
              <label>{{ t('To') }}<select v-model="destination"><option v-for="stop in stops" :key="stop.id" :value="stop.id">{{ stop.name }}</option></select></label>
              <label>{{ t('Depart after') }}<input type="datetime-local" v-model="departure"></label>
            </div>
            <button :disabled="busy">{{ t('Find earliest arrival') }}</button>
          </form>
          <div v-if="journey" class="journey-result">
            <div class="fields" role="group" aria-label="Journey objective">
              <button v-for="option in journeyOptions" :key="option.objective" type="button"
                class="secondary" :aria-pressed="selectedObjective === option.objective" @click="selectJourney(option)">
                {{ option.objective === 'EARLIEST_ARRIVAL' ? t('Earliest arrival') : t('Fewest transfers') }}
                · {{ option.transfers }} transfers
              </button>
            </div>
            <h2>{{ t('Arrival') }} {{ displayTime(journey.arrival) }}</h2>
            <ol class="journey-steps">
              <li v-for="(leg, index) in journey.legs" :key="index">
                <span class="step-number">{{ index + 1 }}</span>
                <div><strong>{{ stopLabel(leg.origin) }} → {{ stopLabel(leg.destination) }}</strong>
                  <small>{{ leg.tripId ? t('Shuttle') : t('Walk') }} · {{ displayTime(leg.departure) }} – {{ displayTime(leg.arrival) }}</small>
                </div>
                <button v-if="leg.tripId && account?.role === 'PASSENGER' && !rebooking" class="secondary" type="button"
                  @click="selectedTrip = leg.tripId; seat = 1; tab = 'My bookings'">{{ t('Book') }}</button>
              </li>
            </ol>
            <button v-if="rebooking && journey.legs.some(l => l.tripId)" :disabled="busy" @click="startDraft">{{ t(draftReplanning ? 'Update remaining' : 'Start replacement') }}</button>
          </div>
        </section>
        <template v-if="tab === 'My bookings'">
          <section v-for="draft in drafts" :key="draft.id" class="card">
            <h2>{{ t('Replacement progress') }}</h2>
            <p>{{ t('Closing keeps confirmed reservations.') }}</p>
            <div v-for="leg in draft.legs" :key="leg.position" class="row">
              <div><strong>{{ leg.position + 1 }} · {{ leg.tripId }}</strong>
                <small>{{ leg.bookingId ? leg.bookingState + ' · ' + t('Seat') + ' ' + leg.seat : t('Awaiting confirmation') }}</small></div>
              <div v-if="!leg.bookingId && draft.legs.find(l => !l.bookingId)?.position === leg.position" class="actions">
                <label>{{ t('Seat') }}<select v-model.number="draftSelection[draft.id + ':' + leg.position]">
                  <option v-for="number in draftSeats[draft.id + ':' + leg.position]" :key="number" :value="number">{{ number }}</option>
                </select></label>
                <button :disabled="busy || !draftSeats[draft.id + ':' + leg.position]?.length" @click="confirmDraft(draft, leg.position)">{{ t('Confirm segment') }}</button>
                <small v-if="!draftSeats[draft.id + ':' + leg.position]?.length">{{ t('No seats available') }}</small>
              </div>
            </div>
            <button v-if="draft.legs.some(l => !l.bookingId)" class="secondary" :disabled="busy" @click="replanRemaining(draft)">{{ t('Replan remaining') }}</button>
            <button class="secondary" :disabled="busy" @click="closeDraft(draft.id)">{{ t('Close replacement') }}</button>
          </section>
          <section class="card"><h2>{{ t('Reserve a seat') }}</h2>
            <form @submit.prevent="book" class="fields">
              <label>{{ t('Trip') }}<select v-model="selectedTrip" aria-label="Trip" required><option disabled value="">{{ t('Select a trip') }}</option>
                <option v-for="trip in bookingTrips" :key="trip.id" :value="trip.id">{{ stopLabel(trip.originId) }} → {{ stopLabel(trip.destinationId) }} · {{ displayTime(trip.departure) }}</option>
              </select></label>
              <small v-if="availability">{{ availability }}</small>
              <label>{{ t('Seat') }}<select v-model.number="seat" required><option v-for="number in availableSeats" :key="number" :value="number">{{ number }}</option></select></label>
              <button :disabled="busy || !availableSeats.length">{{ t('Reserve') }}</button>
            </form>
          </section>
          <section class="card"><h2>My reservations</h2>
            <div v-for="booking in bookings" :key="booking.id" class="row">
              <div><strong>{{ booking.tripId }} · Seat {{ booking.seat }}</strong><small>{{ booking.state }} {{ disruptions[booking.id] ? "· " + publicCategory(disruptions[booking.id].category) : "" }}</small></div>
              <div v-if="disruptions[booking.id]" class="actions">
                <button class="secondary" :disabled="busy" @click="replan(booking.id)">{{ t('Find replacement') }}</button>
                <button class="secondary" :disabled="busy" @click="askRebook(booking.id)">{{ t('Ask assistant') }}</button>
              </div>
              <div v-if="booking.state === 'CONFIRMED'" class="actions">
                <button class="secondary" :disabled="busy" @click="issue(booking.id)">{{ t('Get ticket') }}</button>
                <button class="secondary" :disabled="busy" @click="cancel(booking.id)">{{ t('Cancel') }}</button>
              </div>
            </div>
            <label v-if="ticket">Short-lived ticket code<input :value="ticket" readonly @focus="($event.target as HTMLInputElement).select()"></label>
          </section>
          <section class="card"><h2>Report a trip issue</h2>
            <form class="fields" @submit.prevent="reportIncident">
              <label>Booking<select v-model="incidentTrip" required><option disabled value="">Select trip</option>
                <option v-for="b in bookings.filter(b => b.state !== 'CANCELLED')" :key="b.id" :value="b.tripId">{{ b.tripId }}</option></select></label>
              <label>Category<select v-model="incidentCategory"><option>SERVICE_ISSUE</option><option>SAFETY_CONCERN</option><option>OTHER</option></select></label>
              <button>Report issue</button>
            </form>
            <div v-for="i in incidents" :key="i.id" class="row">{{ i.category }} · {{ i.state }}</div>
          </section>
          <section class="card"><h2>Share journey status</h2>
            <form @submit.prevent="post('/grants', { observerName, expiresAt: epoch() + 3600 })">
              <label>Observer username<input v-model="observerName" required></label><button>Grant for one hour</button>
            </form>
            <div v-for="grant in grants" :key="grant.observerId" class="row">
              <span>{{ grant.observerName }} · Until {{ displayTime(grant.expiresAt) }}</span>
              <button class="secondary" @click="revoke(grant.observerId)">Revoke</button>
            </div>
          </section>
        </template>
        <template v-if="tab === 'Operations'">
          <section class="card"><h2>{{ t('Disruption preview') }}</h2>
            <p>{{ t('Read-only capacity estimate for trips on the selected local date.') }}</p>
            <form @submit.prevent="previewDisruption" class="fields">
              <label>{{ t('Cancelled trip ID') }}<input v-model="previewOriginal" maxlength="36" required></label>
              <label>{{ t('Local service date') }}<input v-model="previewDate" type="date" required></label>
              <label>{{ t('Candidate trip IDs, comma separated') }}<input v-model="previewCandidates" maxlength="600"></label>
              <label>{{ t('Extra trip ID') }}<input v-model="previewExtra" maxlength="36"></label>
              <button :disabled="busy">{{ t('Preview disruption') }}</button>
            </form>
            <div v-if="previewResult" role="status">
              <p>{{ t('Affected') }} {{ previewResult.affected }}</p>
              <p>{{ t('Current capacity') }} {{ previewResult.current.covered }} · {{ t('Remaining') }} {{ previewResult.current.remaining }}</p>
              <p>{{ t('With extra trip') }} {{ previewResult.withExtra.covered }} · {{ t('Remaining') }} {{ previewResult.withExtra.remaining }}</p>
              <ul><li v-for="allocation in previewResult.withExtra.allocations" :key="allocation.tripId">{{ allocation.tripId }} · {{ t('Seats') }} {{ allocation.seats }}</li></ul>
            </div>
          </section>
          <ServiceEditor :api="api" :stops="stops" :trips="trips" @changed="run(refresh)" />
          <section class="card"><h2>Stops and service</h2>
            <form @submit.prevent="post('/stops', { name: stopName, latitude: stopLatitude, longitude: stopLongitude })"><label>Stop name<input v-model="stopName" required maxlength="100"></label>
              <label>Latitude (optional)<input v-model.number="stopLatitude" type="number" step="any" min="-90" max="90"></label>
              <label>Longitude (optional)<input v-model.number="stopLongitude" type="number" step="any" min="-180" max="180"></label><button>Add stop</button></form>
            <form @submit.prevent="createTrip"><div class="fields">
              <label>{{ t('From') }}<select v-model="origin"><option v-for="s in stops" :key="s.id" :value="s.id">{{ s.name }}</option></select></label>
              <label>{{ t('To') }}<select v-model="destination"><option v-for="s in stops" :key="s.id" :value="s.id">{{ s.name }}</option></select></label>
              <label>Departure<input v-model="newDeparture" type="datetime-local" required></label>
              <label>Arrival<input v-model="newArrival" type="datetime-local" required></label>
              <label>Vehicle<input v-model="vehicle" required></label>
              <label>Capacity<input v-model.number="capacity" type="number" min="1" max="100" required></label>
            </div><button>Create trip</button></form>
          </section>
          <section class="card"><h2>Service notice</h2><form @submit.prevent="post('/notices', { body: noticeBody })">
            <label>Notice<input v-model="noticeBody" maxlength="500" required></label><button>Publish notice</button></form></section>
          <section class="card"><h2>Incident queue</h2>
            <p v-if="!incidents.length">No reported issues.</p>
            <div v-for="i in incidents" :key="i.id" class="row">
              <span>{{ i.category }} · {{ i.tripId }} · {{ i.state }}</span>
              <button v-if="i.state === 'OPEN'" class="secondary" @click="acknowledge(i.id)">Acknowledge</button>
            </div>
          </section>
          <section class="card"><h2>Account provisioning</h2>
            <form @submit.prevent="createAccount" class="fields">
              <label>{{ t('Username') }}<input v-model="newUsername" required minlength="3" maxlength="80" autocomplete="off"></label>
              <label>Initial password<input v-model="newPassword" type="password" required minlength="12" maxlength="72" autocomplete="new-password"></label>
              <label>Role<select v-model="newRole"><option>PASSENGER</option><option>OBSERVER</option><option>INSPECTOR</option></select></label>
              <button>Create account</button>
            </form>
          </section>
          <section class="card"><h2>Account management</h2>
            <p>Disabling an account revokes sharing and assignments, cancels future confirmed bookings and invalidates unused tickets. Historical records remain.</p>
            <div v-for="item in accounts" :key="item.id" class="row">
              <span>{{ item.username }} · {{ item.role }} · {{ item.enabled ? 'Enabled' : 'Disabled' }}</span>
              <button v-if="item.enabled && item.role !== 'DISPATCHER'" class="secondary" :disabled="busy"
                @click="manageAccount(item.id, 'disable')">Disable account</button>
              <button v-if="item.enabled" class="secondary" @click="resetAccount = item.id; resetPassword = ''">Reset password</button>
            </div>
            <form v-if="resetAccount" class="fields" @submit.prevent="manageAccount(resetAccount, 'reset-password')">
              <label>New password<input v-model="resetPassword" type="password" minlength="12" maxlength="72" required autocomplete="new-password"></label>
              <button :disabled="busy">Confirm reset</button>
              <button type="button" class="secondary" @click="resetAccount = ''; resetPassword = ''">Cancel</button>
            </form>
          </section>
          <section class="card"><h2>Trip operations</h2>
            <label>{{ t('Trip') }}<select v-model="selectedTrip"><option disabled value="">{{ t('Select a trip') }}</option><option v-for="t in trips" :key="t.id" :value="t.id">{{ t.id }} · {{ displayTime(t.departure) }}</option></select></label>
            <form @submit.prevent="post('/trips/' + selectedTrip + '/cancel', { reason: cancelReason, category: cancelCategory }).then(() => { cancelReason = ''; selectedTrip = '' })">
              <label>Public cancellation category<select v-model="cancelCategory"><option value="OTHER">Service disruption</option><option value="VEHICLE">Vehicle unavailable</option><option value="WEATHER">Weather disruption</option><option value="OPERATIONS">Operational disruption</option></select></label>
              <label>Internal cancellation note<input v-model="cancelReason" maxlength="300" required></label>
              <button :disabled="!selectedTrip">Cancel trip and reservations</button>
            </form>
            <form @submit.prevent="post('/trips/' + selectedTrip + '/simulate', { seconds: delay, progress })">
              <label>Simulated delay in seconds<input v-model.number="delay" type="number" min="0" max="3600"></label>
              <label>Route progress<input v-model.number="progress" type="range" min="0" max="1" step="0.01"></label><button>Update telemetry</button>
            </form>
            <form @submit.prevent="post('/trips/' + selectedTrip + '/reroute', { destinationId: rerouteDestination, arrival: Math.floor(new Date(rerouteArrival).getTime() / 1000) })">
              <label>New destination<select v-model="rerouteDestination" required><option disabled value="">Select</option><option v-for="s in stops" :key="s.id" :value="s.id">{{ s.name }}</option></select></label>
              <label>New arrival<input v-model="rerouteArrival" type="datetime-local" required></label>
              <button :disabled="!selectedTrip">Reroute unbooked trip</button>
            </form>
            <form @submit.prevent="post('/assignments', { inspectorId, tripId: selectedTrip })">
              <label>Inspector<select v-model="inspectorId" required><option disabled value="">Select inspector</option><option v-for="i in inspectors" :key="i.id" :value="i.id">{{ i.username }}</option></select></label><button>Assign inspector</button>
            </form>
          </section>
        </template>
        <section v-if="tab === 'Check in'" class="card"><h2>Validate ticket</h2>
          <form @submit.prevent="board">
            <label>Trip ID<input v-model="selectedTrip" required></label>
            <label>Ticket code<input v-model="code" required autocomplete="off"></label><button>Check in</button>
          </form>
          <p v-if="boardSuccess" role="status">Ticket accepted</p>
        </section>
        <section v-if="tab === 'Shared journeys'" class="card"><h2>Authorized status</h2>
          <div v-for="item in observations" :key="item.passengerId + item.tripId" class="row">
            <span>{{ item.tripId }} · {{ item.state }}</span>
            <button class="secondary" @click="showStatus(item.tripId)">View status</button>
          </div>
          <p v-if="tripStatus">Predicted arrival {{ displayTime(tripStatus.predictedArrival) }} · {{ tripStatus.stale ? 'Scheduled fallback' : 'Recent observation' }}</p>
          <p v-if="!observations.length">No active sharing grants.</p>
        </section>
        <section v-if="tab === 'Assistant'" class="card"><h2>Timetable assistant</h2>
          <form @submit.prevent="ask"><label>{{ t('Question') }}<input v-model="question" required maxlength="500" placeholder="Ask about a stop"></label>
            <label class="check"><input type="checkbox" v-model="confirmJourney"> {{ t('Specify journey details') }}</label>
            <template v-if="confirmJourney">
              <label>{{ t('Origin') }}<select v-model="assistantOrigin" required><option disabled value="">Select</option><option v-for="s in stops" :key="s.id" :value="s.id">{{ s.name }}</option></select></label>
              <label>{{ t('Destination') }}<select v-model="assistantDestination" required><option disabled value="">Select</option><option v-for="s in stops" :key="s.id" :value="s.id">{{ s.name }}</option></select></label>
              <label>{{ t('Departure in local time') }}<input v-model="assistantDeparture" type="datetime-local"></label>
              <label>{{ t('Arrival deadline in device time') }}<input v-model="assistantArriveBy" type="datetime-local"></label>
            </template>
            <label v-if="!confirmJourney || (!assistantDeparture && !assistantArriveBy)">{{ t('Time zone') }}<input v-model="assistantZone" required maxlength="80"></label>
            <small v-else>{{ t('Time zone') }} · {{ Intl.DateTimeFormat().resolvedOptions().timeZone }}</small>
            <label class="check"><input type="checkbox" v-model="external">{{ t('Allow external model for public timetable facts') }}</label>
            <button :disabled="busy">{{ t('Ask') }}</button>
          </form>
          <div v-if="answer"><p>{{ answer.text }}</p><small>{{ t('Source') }} · {{ answer.provider }}</small>
            <button v-if="answer.resolution?.intent === 'clarify'" class="secondary" @click="confirmJourney = true">
              {{ t('Specify journey details') }}
            </button>
            <p v-if="answer.resolution?.arriveBy">{{ t('Arrival') }} ≤ {{ answer.resolution.arriveByLocal || displayTime(answer.resolution.arriveBy) }}</p>
            <p v-if="answer.resolution?.departure && answer.resolution.intent !== 'general'">
              {{ answer.resolution.intent }} · {{ stopLabel(answer.resolution.origin || '') }} → {{ stopLabel(answer.resolution.destination || '') }}
              · {{ answer.resolution.departureLocal || displayTime(answer.resolution.departure) }} · {{ answer.resolution.zone }}
            </p>
            <p v-for="notice in answer.notices" :key="notice.id">{{ notice.body }}</p>
            <div v-for="option in answer.recommendations ?? []" :key="option.objective" class="card">
              <h3>{{ t(option.objective === 'EARLIEST_ARRIVAL' ? 'Earliest arrival' : 'Fewest transfers') }}</h3>
              <p>{{ t('Arrival') }} {{ option.legs.at(-1)?.arrivalLocal || displayTime(option.arrival) }} · {{ option.transfers }} {{ t('Transfers') }}</p>
              <ol>
                <li v-for="(leg, index) in option.legs" :key="index">
                  {{ stopLabel(leg.origin) }} → {{ stopLabel(leg.destination) }} · {{ leg.departureLocal || displayTime(leg.departure) }} – {{ leg.arrivalLocal || displayTime(leg.arrival) }}
                  <small>{{ leg.tripId || t('Walk') }} · {{ t(leg.state) }} {{ leg.availableSeats ?? '' }} · {{ t(leg.freshness || 'UNKNOWN') }}</small>
                  <small v-if="leg.checkedAt">{{ t('Checked') }} {{ leg.checkedAtLocal || displayTime(leg.checkedAt) }}</small>
                  <strong v-if="leg.transferRisk" role="status">{{ t('Transfer at risk') }}</strong>
                  <button v-if="leg.tripId" class="secondary" :disabled="busy" @click="checkSeats(leg.tripId)">{{ t('Check seats') }}</button>
                  <small v-if="leg.tripId && checkedSeats[leg.tripId]">{{ checkedSeats[leg.tripId] }}</small>
                </li>
              </ol>
              <button v-if="account?.role === 'PASSENGER'" :disabled="busy" @click="continueRecommendation(option)">
                {{ t(assistantBooking ? 'Start replacement' : 'Continue to booking') }}
              </button>
            </div>
            <p v-if="answer.journey && !answer.recommendations?.length">{{ t('Earliest arrival') }} {{ displayTime(answer.journey.arrival) }}</p>
            <div v-for="trip in answer.sources" :key="trip.id" class="row">{{ stopLabel(trip.originId) }} → {{ stopLabel(trip.destinationId) }} · {{ displayTime(trip.departure) }}</div>
          </div>
        </section>
      </main>
    </template>
  </div>
</template>
