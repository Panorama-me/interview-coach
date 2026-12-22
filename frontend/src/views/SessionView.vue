<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import Icon from '../Icon.vue'
import InterviewForm from './InterviewForm.vue'
import ReportView from './ReportView.vue'
import { api, post } from '../api'
import { saveDraft } from '../drafts'
import { statusNames } from '../interview'

const props = defineProps({ id: String, roles: Array, starting: Boolean })
defineEmits(['start'])

const session = ref(null)
const error = ref('')
const loading = ref(true)
const working = ref(false)
const role = computed(() => props.roles.find(item => item.id === session.value?.role))
const waiting = computed(() => ['QUEUED', 'RUNNING'].includes(session.value?.status))
const endpoint = '/sessions/' + encodeURIComponent(props.id)
const events = ref([])
let stream
watch(() => session.value?.status, state => {
  if (state && state !== 'ACTIVE') saveDraft(props.id, 0, '')
  if (!state || ['COMPLETE','FAILED'].includes(state)) {
    stream?.close()
    stream = null
  } else if (!stream) {
    stream = new EventSource('/api' + endpoint + '/events')
    stream.onmessage = event => { events.value = [...events.value.slice(-11), event.data] }
  }
})
let timer
let disposed = false

async function load() {
  try {
    const data = await api(endpoint)
    if (!disposed) {
      error.value = ''
      session.value = data
    }
  } catch (failure) {
    if (!disposed) error.value = failure.message
  } finally {
    if (!disposed) loading.value = false
  }
}

async function poll() {
  if (disposed || !waiting.value) return
  await load()
  if (!disposed && waiting.value) timer = setTimeout(poll, 1800)
}

function update(data) {
  error.value = ''
  session.value = data
  if (data.status !== 'ACTIVE') window.scrollTo(0, 0)
}

async function changeSession(action) {
  if (working.value) return
  working.value = true
  error.value = ''
  try {
    const data = await post(endpoint + '/' + action)
    if (!disposed) update(data)
  } catch (failure) {
    if (!disposed) error.value = failure.message
  } finally {
    if (!disposed) working.value = false
  }
}

watch(waiting, pending => {
  clearTimeout(timer)
  if (pending) timer = setTimeout(poll, 900)
})
onMounted(load)
onBeforeUnmount(() => {
  disposed = true
  stream?.close()
  clearTimeout(timer)
})
</script>

<template>
  <a class="text-link back" href="#home"><Icon name="back" :size="16" />返回模拟面试</a>
  <div v-if="error" class="notice" role="alert"><Icon name="info" :size="18" />{{ error }}</div>
  <template v-if="session">
    <div class="page-heading interview-heading">
      <h1>{{ role?.name || session.role }}<span> · {{ session.report ? '评估报告' : '模拟面试' }}</span></h1>
      <span class="pill" :class="{ completed: session.status === 'COMPLETE' }">{{ statusNames[session.status] }}</span>
    </div>
    <InterviewForm v-if="session.status === 'ACTIVE'" :session="session" :role="role" :events="events" :working="working"
                   @update="update" @finish="changeSession('finish')" />
    <ReportView v-else-if="session.report" :session="session" :report="session.report" :turns="session.turns" :starting="starting"
                @practice="$emit('start', session.role, $event.topic, { questionId: $event.questionId, excludeId: $event.excludeId })" />
    <section v-else class="panel state-panel" aria-live="polite">
      <Icon :name="waiting ? 'clock' : 'info'" :size="28" />
      <h2>{{ waiting ? '正在生成面试报告' : '报告生成失败' }}</h2>
      <p>{{ waiting ? (events.at(-1) || '评估完成后，报告会自动显示。') : (session.jobError || '请稍后重试。') }}</p>
      <button v-if="!waiting" class="primary" type="button" :disabled="working" @click="changeSession('retry')">
        <Icon name="refresh" :size="17" />重试报告
      </button>
    </section>
  </template>
  <p v-else-if="loading" class="panel empty" role="status">正在载入面试…</p>
</template>
