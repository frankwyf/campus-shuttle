<script setup lang="ts">
import ScheduleImport from './ScheduleImport.vue'
import { computed, onMounted, reactive, ref } from 'vue'
import type { Api, Stop, Trip } from './api'

type Named = { id: string; name: string }
type Template = { id: string; routeId: string; vehicleId: string; calendarId: string; localDeparture: string }
const props = defineProps<{ api: Api; stops: Stop[]; trips: Trip[] }>()
const emit = defineEmits<{ changed: [] }>()
const routes = ref<Named[]>([]), vehicles = ref<Named[]>([]), calendars = ref<Named[]>([])
const templates = ref<Template[]>([])
const signals = ref<{ tripId: string; reserved: number; capacity: number; utilization: number; suggestion: string }[]>([])
const error = ref(''), busy = ref(false)
const route = reactive({ name: '', originId: '', destinationId: '' })
const vehicle = reactive({ name: '', capacity: 20 })
const calendar = reactive({ name: '', zone: 'UTC', startDate: '', endDate: '', weekdayMask: 31 })
const template = reactive({ routeId: '', vehicleId: '', calendarId: '', localDeparture: '09:00', durationSeconds: 600 })
const exception = reactive({ calendarId: '', date: '', enabled: false })
const publish = reactive({ templateId: '', date: '' })
const footpath = reactive({ originId: '', destinationId: '', seconds: 600 })
const weekdays = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']
const label = (items: Named[], id: string) => items.find(x => x.id === id)?.name ?? id
const tripLabel = (id: string) => {
  const trip = props.trips.find(t => t.id === id)
  const stop = (key: string) => props.stops.find(s => s.id === key)?.name ?? key
  return trip ? stop(trip.originId) + ' → ' + stop(trip.destinationId) : id
}
const templateLabel = (t: Template) => label(routes.value, t.routeId) + ' · ' + t.localDeparture
function day(index: number) { return (calendar.weekdayMask & (1 << index)) !== 0 }
function toggle(index: number) { calendar.weekdayMask ^= 1 << index }
async function load() {
  const data = await Promise.all([
    props.api.request<Named[]>('/routes'), props.api.request<Named[]>('/vehicles'),
    props.api.request<Named[]>('/calendars'), props.api.request<Template[]>('/templates'),
    props.api.request<typeof signals.value>('/insights/capacity')
  ])
  ;[routes.value, vehicles.value, calendars.value, templates.value, signals.value] = data
}
async function submit(path: string, body: unknown) {
  busy.value = true; error.value = ''
  try { await props.api.request(path, 'POST', body); await load(); emit('changed') }
  catch (e) { error.value = e instanceof Error ? e.message : 'Request failed' }
  finally { busy.value = false }
}
onMounted(() => load().catch(e => { error.value = String(e) }))
const days = computed(() => weekdays.map((name, index) => ({ name, index })))
</script>

<template>
  <ScheduleImport :api="api" @changed="emit('changed')" />
  <section class="card"><p class="eyebrow">Operations overview</p><h2>Capacity signals</h2>
    <p class="muted">Advisory based on current reservations. Review before changing service.</p>
    <div class="signal-grid">
      <div v-for="s in signals" :key="s.tripId" class="signal-card">
        <strong>{{ tripLabel(s.tripId) }}</strong>
        <span>{{ s.reserved }} / {{ s.capacity }} seats</span>
        <div class="signal-track" role="progressbar" :aria-label="tripLabel(s.tripId)" :aria-valuenow="s.reserved" :aria-valuemax="s.capacity">
          <div :style="{ width: Math.min(100, s.utilization * 100) + '%' }"></div>
        </div>
        <small>{{ s.suggestion }}</small>
      </div>
    </div>
    <p v-if="!signals.length">No upcoming capacity signals.</p>
  </section>
  <p v-if="error" class="error" role="alert">{{ error }}</p>
  <section class="card"><h2>Service routes and vehicles</h2>
    <form class="fields" @submit.prevent="submit('/routes', route)">
      <label>Route name<input v-model="route.name" required maxlength="100"></label>
      <label>From<select v-model="route.originId" required><option disabled value="">Select</option><option v-for="s in stops" :key="s.id" :value="s.id">{{ s.name }}</option></select></label>
      <label>To<select v-model="route.destinationId" required><option disabled value="">Select</option><option v-for="s in stops" :key="s.id" :value="s.id">{{ s.name }}</option></select></label>
      <button :disabled="busy">Create route</button>
    </form>
    <form class="fields" @submit.prevent="submit('/vehicles', vehicle)">
      <label>Vehicle name<input v-model="vehicle.name" required maxlength="80"></label>
      <label>Capacity<input v-model.number="vehicle.capacity" type="number" min="1" max="100" required></label>
      <button :disabled="busy">Register vehicle</button>
    </form>
  </section>
  <section class="card"><h2>Service calendar</h2>
    <form @submit.prevent="submit('/calendars', calendar)">
      <div class="fields">
        <label>Name<input v-model="calendar.name" required maxlength="100"></label>
        <label>IANA time zone<input v-model="calendar.zone" required></label>
        <label>Start<input v-model="calendar.startDate" type="date" required></label>
        <label>End<input v-model="calendar.endDate" type="date" required></label>
      </div>
      <div class="actions"><label v-for="d in days" :key="d.index" class="check"><input type="checkbox" :checked="day(d.index)" @change="toggle(d.index)">{{ d.name }}</label></div>
      <button :disabled="busy">Create calendar</button>
    </form>
    <form class="fields" @submit.prevent="submit('/calendars/' + exception.calendarId + '/exceptions', { date: exception.date, enabled: exception.enabled })">
      <label>Calendar<select v-model="exception.calendarId" required><option disabled value="">Select</option><option v-for="c in calendars" :key="c.id" :value="c.id">{{ c.name }}</option></select></label>
      <label>Exception date<input v-model="exception.date" type="date" required></label>
      <label>Service<select v-model="exception.enabled"><option :value="false">Off</option><option :value="true">On</option></select></label>
      <button :disabled="busy">Set exception</button>
    </form>
  </section>
  <section class="card"><h2>Trip templates</h2>
    <form class="fields" @submit.prevent="submit('/templates', template)">
      <label>Route<select v-model="template.routeId" required><option disabled value="">Select</option><option v-for="r in routes" :key="r.id" :value="r.id">{{ r.name }}</option></select></label>
      <label>Vehicle<select v-model="template.vehicleId" required><option disabled value="">Select</option><option v-for="v in vehicles" :key="v.id" :value="v.id">{{ v.name }}</option></select></label>
      <label>Calendar<select v-model="template.calendarId" required><option disabled value="">Select</option><option v-for="c in calendars" :key="c.id" :value="c.id">{{ c.name }}</option></select></label>
      <label>Local departure<input v-model="template.localDeparture" type="time" required></label>
      <label>Duration in seconds<input v-model.number="template.durationSeconds" type="number" min="60" max="86400" required></label>
      <button :disabled="busy">Create template</button>
    </form>
    <form class="fields" @submit.prevent="submit('/templates/' + publish.templateId + '/publish', { date: publish.date })">
      <label>Template<select v-model="publish.templateId" required><option disabled value="">Select</option><option v-for="t in templates" :key="t.id" :value="t.id">{{ templateLabel(t) }}</option></select></label>
      <label>Service date<input v-model="publish.date" type="date" required></label>
      <button :disabled="busy">Publish day</button>
    </form>
  </section>
  <section class="card"><h2>Walking connection</h2>
    <form class="fields" @submit.prevent="submit('/footpaths', footpath)">
      <label>From<select v-model="footpath.originId" required><option disabled value="">Select</option><option v-for="s in stops" :key="s.id" :value="s.id">{{ s.name }}</option></select></label>
      <label>To<select v-model="footpath.destinationId" required><option disabled value="">Select</option><option v-for="s in stops" :key="s.id" :value="s.id">{{ s.name }}</option></select></label>
      <label>Seconds<input v-model.number="footpath.seconds" type="number" min="1" max="86400" required></label>
      <button :disabled="busy">Save connection</button>
    </form>
  </section>
</template>
