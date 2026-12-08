<script setup>
import { computed, ref, toRef } from 'vue'
import Icon from '../Icon.vue'
import InterviewerPanel from '../InterviewerPanel.vue'
import { post } from '../api'
import { dimensions, kinds } from '../interview'
import { useInterviewAudio } from '../useInterviewAudio'
import { useQuestionSpeech } from '../useQuestionSpeech'

const props = defineProps({ session: Object, role: Object, working: Boolean })
const emit = defineEmits(['update', 'finish'])
const error = ref('')
const draft = ref('')
const submitting = ref(false)
let requestId
const currentSession = toRef(props, 'session')

const {
  transcript, pendingAudio, recording, openingMicrophone, transcribing, elapsed,
  reset, toggleRecording, retry,
} = useInterviewAudio(currentSession, text => { draft.value = text }, message => { error.value = message })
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
    draft.value = ''
    requestId = null
    reset()
    emit('update', data)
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
  <div class="interview-layout">
    <InterviewerPanel :state="speechState" :recording="recording" />
    <section class="panel interview-panel" aria-labelledby="current-question">
      <div class="question-meta">
        <span>{{ session.followUp ? '追问' : kinds[session.kind] }} <b>·</b> {{ session.topic }}</span>
        <span>第 <strong>{{ session.questionNumber }}</strong> / {{ session.totalQuestions }} 题</span>
      </div>
      <div class="question-progress" role="progressbar" aria-label="主问题进度" :aria-valuenow="session.questionNumber"
           aria-valuemin="0" :aria-valuemax="session.totalQuestions">
        <span v-for="number in session.totalQuestions" :key="number" :class="{ reached: number <= session.questionNumber }"></span>
      </div>
      <h2 id="current-question" class="question-title">{{ session.prompt }}</h2>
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

      <form class="answer-form" @submit.prevent="answer">
        <label for="answer">你的回答</label>
        <textarea id="answer" v-model="draft" maxlength="4500" rows="6"
                  placeholder="输入你的思路，说明判断依据和验证方法…" :disabled="submitting || working"></textarea>
        <p v-if="transcript" class="transcript-note" role="status">
          转写完成，可校对后提交 <span>· {{ transcript.metrics.charactersPerMinute }} 字符/分钟 · {{ transcript.metrics.longPauses }} 次长停顿</span>
        </p>
        <div v-if="error" class="notice" role="alert"><Icon name="info" :size="18" />{{ error }}</div>
        <div class="answer-actions">
          <div class="record-actions">
            <button class="secondary" :class="{ recording }" type="button" :disabled="submitting || working || audioBusy"
                    @click="recordAnswer"><Icon :name="recording ? 'stop' : 'mic'" :size="18" />{{ recordingLabel }}</button>
            <button v-if="pendingAudio && !audioBusy" class="text-link bare" type="button" :disabled="busy" @click="retry">重试转写</button>
          </div>
          <button class="primary" type="submit" :disabled="!draft.trim() || busy">
            {{ submitting ? '正在提交…' : '提交回答' }} <Icon name="arrow" :size="17" />
          </button>
        </div>
      </form>
    </section>

    <aside class="interview-aside" aria-label="面试辅助信息">
      <section v-if="role" class="panel compact">
        <h2>岗位评分权重</h2>
        <dl class="rubric">
          <div v-for="([key, name], n) in dimensions" :key="key"><dt>{{ name }}</dt><dd>{{ role.weights[n] }}%</dd></div>
        </dl>
      </section>
      <section v-if="session.turns.length" class="panel compact">
        <h2>已作答 <span class="subtle-count">{{ session.turns.length }}</span></h2>
        <details v-for="turn in session.turns" :key="turn.ordinal" class="answer-history">
          <summary>{{ turn.prompt }}</summary><p>{{ turn.answer }}</p>
        </details>
      </section>
      <button type="button" class="secondary end-interview" :disabled="!session.turns.length || busy" @click="finish">
        <Icon name="exit" :size="18" />结束并生成报告
      </button>
    </aside>
  </div>
</template>
