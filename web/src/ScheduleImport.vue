<script setup lang="ts">
import { ref } from 'vue'
import type { Api } from './api'
const props = defineProps<{ api: Api }>()
const emit = defineEmits<{ changed: [] }>()
const csv = ref('route_id,vehicle_id,calendar_id,local_departure,duration_seconds,service_date\n')
const preview = ref<{ digest: string; rows: number; issues: { line: number; message: string }[] } | null>(null)
const message = ref('')
const busy = ref(false)
async function inspect() {
  busy.value = true; message.value = ''
  try { preview.value = await props.api.request('/schedule-import/preview', 'POST', { csv: csv.value }) }
  catch (e) { message.value = String(e) }
  finally { busy.value = false }
}
async function confirm() {
  if (!preview.value || preview.value.issues.length) return
  busy.value = true
  try {
    const result = await props.api.request<{ created: number }>('/schedule-import/confirm', 'POST', { csv: csv.value, digest: preview.value.digest })
    message.value = 'Published ' + result.created + ' services.'; preview.value = null; emit('changed')
  } catch (e) { message.value = String(e) }
  finally { busy.value = false }
}
</script>
<template>
  <section class="card">
    <h2>Import timetable CSV</h2>
    <p>Use existing route, vehicle and calendar IDs. Dates use the calendar time zone. Up to 500 rows.</p>
    <label>CSV<textarea v-model="csv" rows="6" maxlength="131072" @input="preview = null"></textarea></label>
    <div class="actions">
      <button :disabled="busy" @click="inspect">Preview</button>
      <button :disabled="busy || !preview || !!preview.issues.length" @click="confirm">Confirm publication</button>
    </div>
    <div v-if="preview">
      <p>{{ preview.rows }} {{ preview.rows === 1 ? 'row' : 'rows' }} ready for review</p>
      <ol><li v-for="(line, index) in csv.trim().split(/\r?\n/).slice(1, 6)" :key="index">{{ line }}</li></ol>
    </div>
    <p v-for="issue in preview?.issues" :key="issue.line" class="error">Line {{ issue.line }} · {{ issue.message }}</p>
    <p role="status">{{ message }}</p>
  </section>
</template>
