<script setup>
import { computed, ref, toRef, onBeforeUnmount, nextTick, watch } from 'vue'
import { readDraft, saveDraft } from '../drafts'
import Icon from '../Icon.vue'
import InterviewerPanel from '../InterviewerPanel.vue'
import { post } from '../api'
import { dimensions, kinds } from '../interview'
import { useInterviewAudio } from '../useInterviewAudio'
import { useQuestionSpeech } from '../useQuestionSpeech'

const props = defineProps({ session: Object, role: Object, working: Boolean, events: Array })
const emit = defineEmits(['update', 'finish'])
const error = ref('')
const draft = ref(readDraft(props.session.id, props.session.version))
const remember = ref(Boolean(draft.value))
const storageError = ref(false)
watch([remember, draft], ([enabled, text]) => {
  storageError.value = !saveDraft(props.session.id, props.session.version, enabled ? text : '')
}, { flush: 'sync' })
const panel = ref(null)
const focused = ref(false)
const submitting = ref(false)
let requestId
const currentSession = toRef(props, 'session')

const {
  caption, transcript, pendingAudio, recording, openingMicrophone, transcribing, elapsed,
  reset, toggleRecording, retry,
} = useInterviewAudio(currentSession, text => { draft.value = [draft.value.trim(), text].filter(Boolean).join('\n').slice(0,4500) }, message => { error.value = message })
const {
  autoplay, state: speechState, error: speechError, stop: stopSpeech, togglePlayback, toggleAutoplay,
} = useQuestionSpeech(currentSession)

const audioBusy = computed(() => openingMicrophone.value || transcribing.value)
const busy = computed(() => props.working || submitting.value || recording.value || audioBusy.value)
const speechBusy = computed(() => ['loading', 'playing'].includes(speechState.value))
const playbackLabel = computed(() => ({
  loading: '取消播报', playing: '停止播报', blocked: '开启语音播报',
})[speechState.value] || '播放题目')
const recordingLabel = computed(() => {
  if (recording.value) return '结束录音 ' + elapsed.value + ' 秒'
  if (openingMicrophone.value) return '正在打开麦克风…'
  if (transcribing.value) return '正在转写…'
  return '录音回答'
})

const now = ref(Date.now())
const ticker = setInterval(() => { now.value = Date.now() }, 1000)
onBeforeUnmount(() => clearInterval(ticker))
const remaining = computed(() => {
  const seconds = Math.ceil((new Date(props.session.createdAt).getTime() - now.value) / 1000) + props.session.plan.minutes * 60
  return seconds <= 0 ? '本轮提交后结束' : Math.floor(seconds / 60) + ':' + String(seconds % 60).padStart(2, '0')
})

async function answer() {
  if (!draft.value.trim() || busy.value) return
  stopSpeech()
  submitting.value = true
  error.value = ''
  requestId ||= crypto.randomUUID()
  try {
    const data = await post('/sessions/' + props.session.id + '/answers', {
      requestId,
      version: props.session.version,
      text: draft.value.trim(),
      transcriptId: transcript.value?.id,
    })
    remember.value = false
    draft.value = ''
    requestId = null
    reset()
    emit('update', data)
    await nextTick()
    if (panel.value?.getBoundingClientRect().top < 0) panel.value.scrollIntoView({ block: 'start' })
  } catch (failure) {
    error.value = failure.message
  } finally {
    submitting.value = false
  }
}

function recordAnswer() {
  if (!recording.value) stopSpeech()
  toggleRecording()
}

function finish() {
  stopSpeech()
  emit('finish')
}
</script>

<template>
  <div class="interview-layout" :class="{ focused }">
    <InterviewerPanel v-show="!focused" :state="submitting ? 'thinking' : speechState" :recording="recording" />
    <section ref="panel" class="panel interview-panel" aria-labelledby="current-question">
      <div v-if="session.plan.mode" class="brief-line">
        <button class="bare focus-toggle" type="button" :aria-pressed="focused" @click="focused = !focused">
          <Icon :name="focused ? 'grid' : 'target'" :size="17"/>{{ focused ? '显示侧栏' : '专注模式' }}
        </button>
        <span class="brief-mode">{{ session.plan.mode }}面试 · {{ session.plan.style }} · {{ session.difficulty }}</span>
        <span class="timer"><Icon name="clock" :size="15" /> {{ remaining }}</span>
      </div>
      <div class="question-meta">
        <span>{{ session.followUp ? '追问' : kinds[session.kind] }} <b>·</b> {{ session.topic }}</span>
        <span>第 <strong>{{ session.questionNumber }}</strong> / {{ session.totalQuestions }} 题</span>
      </div>
      <div class="question-progress" role="progressbar" aria-label="主问题进度" :aria-valuenow="session.questionNumber"
           aria-valuemin="0" :aria-valuemax="session.totalQuestions">
        <span v-for="number in session.totalQuestions" :key="number" :class="{ reached: number <= session.questionNumber }"></span>
      </div>
      <h2 :key="session.version" aria-live="polite" id="current-question" class="question-title">{{ session.prompt }}</h2>
      <div class="question-actions">
        <button class="text-link bare" type="button" :disabled="busy" @click="togglePlayback">
          <Icon :name="speechBusy ? 'stop' : 'volume'" :size="17" />{{ playbackLabel }}
        </button>
        <button class="autoplay-switch bare" type="button" role="switch" :aria-checked="autoplay"
                :disabled="busy" @click="toggleAutoplay">
          <span aria-hidden="true"></span>自动播报
        </button>
      </div>
      <p v-if="speechError" class="speech-error" role="status">{{ speechError }}</p>

      <form class="answer-form" :class="{ spoken: session.plan.input === '语音' }" @submit.prevent="answer">
        <label for="answer"><span class="hint">{{ draft.length }} / 4500</span>{{ session.plan.input === '语音' ? '录音后可在此校对，也可以直接输入' : '你的回答' }}</label>
        <p v-if="recording" class="live-copy">{{ caption }}</p>
        <textarea id="answer" v-model="draft" maxlength="4500" :rows="session.plan.input === '语音' && !draft ? 3 : 6"
                  placeholder="输入你的思路，说明判断依据和验证方法…" :disabled="submitting || working || audioBusy"></textarea>
        <label class="hint"><input v-model="remember" type="checkbox"> 在此标签页暂存本题文字草稿</label>
        <p v-if="storageError" role="alert">无法更新暂存内容，请检查浏览器存储设置。</p>
        <p v-if="transcript" class="transcript-note" role="status">
          转写完成，可校对后提交 <span>· {{ transcript.metrics.charactersPerMinute }} 字符/分钟 · {{ transcript.metrics.longPauses }} 次长停顿</span>
        </p>
        <p v-if="submitting && events.length" class="live-copy" role="status">{{ events.at(-1) }}…</p>
        <div v-if="error" class="notice" role="alert"><Icon name="info" :size="18" />{{ error }}</div>
        <div class="answer-actions">
          <div v-if="session.plan.input !== '文字'" class="record-actions">
            <button class="secondary" :class="{ recording }" type="button" :disabled="submitting || working || audioBusy"
                    @click="recordAnswer"><Icon :name="recording ? 'stop' : 'mic'" :size="18" />{{ recordingLabel }}</button>
            <button v-if="pendingAudio && !audioBusy" class="text-link bare" type="button" :disabled="busy" @click="retry">重试转写</button>
          </div>
          <button class="primary" type="submit" :disabled="!draft.trim() || busy">
            {{ submitting ? '正在提交…' : '提交回答' }} <Icon name="arrow" :size="17" />
          </button>
        </div>
      </form>
      <div class="interview-bottom">
        <span class="hint"><Icon name="check" :size="15" /> 已提交的回答自动保存</span>
      <button type="button" class="bare end-interview" :disabled="!session.turns.length || busy" @click="finish">
        <Icon name="exit" :size="18" />结束并生成报告
      </button>
      </div>
    </section>

    <aside v-show="!focused" class="interview-aside" aria-label="面试辅助信息">
      <section class="panel compact" v-if="session.plan.goals">
        <h2>本场安排</h2>
        <ol class="goals">
          <li v-for="(topic,i) in session.plan.goals" :key="i" :class="{ done: i+1 < session.questionNumber }" :aria-current="i+1 === session.questionNumber ? 'step' : null">
            <span><Icon v-if="i+1 < session.questionNumber" name="check" :size="13"/><template v-else>{{ i+1 }}</template></span>{{ topic }}
          </li>
        </ol>
        <p class="hint">{{ session.plan.basis }}</p>
        <details v-if="session.plan.project"><summary>项目摘要</summary>{{ session.plan.project }}</details>
      </section>
      <details v-if="role" class="panel compact">
        <summary>岗位评分权重</summary>
        <dl class="rubric">
          <div v-for="([key, name], n) in dimensions" :key="key"><dt>{{ name }}</dt><dd>{{ role.weights[n] }}%</dd></div>
        </dl>
      </details>
      <details class="panel compact" v-if="events.length">
        <summary>处理记录</summary><p v-for="(item,i) in events" :key="i" class="hint">{{ item }}</p>
      </details>
      <section v-if="session.turns.length" class="panel compact">
        <h2>已作答 <span class="subtle-count">{{ session.turns.length }}</span></h2>
        <details v-for="turn in session.turns" :key="turn.ordinal" class="answer-history">
          <summary>{{ turn.prompt }}</summary><p>{{ turn.answer }}</p>
        </details>
      </section>
    </aside>
  </div>
</template>
