<script setup>
import { computed, shallowRef, onMounted, onBeforeUnmount, ref } from 'vue'
import ReportPanel from '../ReportPanel.vue'
import { api } from '../api'
import Icon from '../Icon.vue'
import { dimensions, emotions } from '../interview'

const props = defineProps({ session: Object, report: Object, turns: Array, starting: Boolean })
defineEmits(['practice'])
const Radar = shallowRef(null)
const chartFailed = ref(false)
async function loadChart() {
  chartFailed.value = false
  try {
    Radar.value = (await import('../Radar.vue')).default
  } catch {
    chartFailed.value = true
  }
}
onMounted(loadChart)
const previous = ref()
const actions = { FOLLOW_UP: '追问', NEXT: '下一题', CLARIFY: '澄清', HINT: '提示', CHANGE_TOPIC: '换考点',
  INCREASE_DIFFICULTY: '提高难度', DECREASE_DIFFICULTY: '降低难度', FINISH: '结束面试' }
const tools = { PROFILE:'能力画像', HISTORY:'历史作答', KNOWLEDGE:'考点资料', SPEECH:'录音指标',
  QUESTIONS:'后续题目', RUBRIC:'岗位量表', PRACTICE:'复练建议' }
const groups = computed(() => {
  const byId = new Map()
  for (const turn of props.report.turns) {
    if (!byId.has(turn.questionId)) byId.set(turn.questionId, [])
    byId.get(turn.questionId).push({ ...turn, decision: props.session.decisions?.[turn.ordinal] })
  }
  return [...byId.values()]
})
let collapsed = []
function expand() {
  collapsed = [...document.querySelectorAll('main details:not([open])')]
  collapsed.forEach(d => { d.open = true })
}
function restore() { collapsed.forEach(d => { d.open = false }); collapsed = [] }
function printReport() { window.print() }
onMounted(async () => {
  window.addEventListener('beforeprint', expand)
  window.addEventListener('afterprint', restore)
  try {
    const history = await api('/sessions')
    previous.value = history.find(r => r.role === props.session.role && r.scores && r.createdAt < props.session.createdAt)
  } catch { /* Current evaluation remains available offline. */ }
})
onBeforeUnmount(() => {
  window.removeEventListener('beforeprint', expand)
  window.removeEventListener('afterprint', restore)
})
</script>

<template>
  <div class="report-tools">
    <span>{{ session.plan.mode || '常规' }}面试 · {{ groups.length }} 道主问题 · {{ turns.length }} 轮回答</span>
    <button class="secondary" @click="printReport"><Icon name="down" :size="17"/>打印 / 保存 PDF</button>
  </div>
  <div class="report-overview">
    <ReportPanel class="score-summary">
      <template #title>综合得分</template>
      <p class="big-score">{{ report.totalScore }} <small>/ 100</small></p>
      <p>{{ report.summary }}</p>
    </ReportPanel>
    <component v-if="Radar" :is="Radar" class="panel" :scores="report.scores" :previous="previous?.scores" />
    <div v-else class="panel radar" role="status">
      <template v-if="chartFailed">图表加载失败，分数仍可查看。
        <button class="text-link bare" type="button" @click="loadChart">重试加载图表</button>
      </template>
      <span v-else>正在加载能力图表…</span>
    </div>
    <ReportPanel class="score-dimensions" aria-label="能力维度">
      <template #title>能力维度</template>
      <div v-for="([key, name], n) in dimensions" :key="key" class="score-row">
        <span>{{ name }} <small>{{ report.weights[n] }}%</small></span>
        <div class="score-track" aria-hidden="true"><span :style="{ width: report.scores[key] + '%' }"></span></div>
        <strong>{{ report.scores[key] }}</strong>
      </div>
    </ReportPanel>
  </div>

  <section class="panel compact speech-report">
    <h2><Icon name="mic" :size="19" /> 语音表达</h2>
    <template v-if="report.speech">
      <dl class="speech-metrics">
        <div><dt>语速</dt><dd>{{ report.speech.pace }} <small>字符/分钟</small></dd></div>
        <div><dt>长停顿</dt><dd>{{ report.speech.pauses }} <small>次</small></dd></div>
        <div v-if="report.speech.deliveryScore != null"><dt>自信表达训练指数</dt><dd>{{ report.speech.deliveryScore }} <small>/ 100</small></dd></div>
      </dl>
      <p class="text-muted">{{ report.speech.suggestion }}</p>
      <details class="speech-details">
        <summary>查看录音分析</summary>
        <p v-if="report.speech.labels.length">语音情感标签：{{ report.speech.labels.map(key => emotions[key] || key).join('、') }}</p>
        <p v-for="turn in turns.filter(item => item.speech)" :key="turn.ordinal">第 {{ turn.ordinal + 1 }} 轮：{{ turn.speech.clarity }}</p>
      </details>
    </template>
    <p v-else class="text-muted">本场使用文字作答，语音维度未测。</p>
  </section>

  <section class="page-section" aria-labelledby="feedback-heading">
    <div class="section-heading"><h2 id="feedback-heading">逐题反馈</h2></div>
    <article class="feedback-group" v-for="(group,i) in groups" :key="group[0].questionId">
      <div class="report-tools">
        <strong>第 {{ i+1 }} 题 · {{ group[0].topic }}</strong>
        <div><button class="text-link bare" :disabled="starting" @click="$emit('practice', group[0])">重答原题</button>
        <button class="text-link bare" :disabled="starting" @click="$emit('practice', { topic: group[0].topic, excludeId: group[0].questionId })">同考点换题</button></div>
      </div>
    <details v-for="turn in group" :key="turn.ordinal" :open="i === 0" class="panel detail-row feedback">
      <summary>
        <span><span class="tag">{{ turns[turn.ordinal].followUp ? '追问' : '主问题' }}</span>{{ turn.prompt }}</span>
        <span class="detail-score"><strong>{{ turn.weightedScore }} 分</strong><Icon name="chevron" :size="18" /></span>
      </summary>
      <div class="detail-body">
        <details class="explain"><summary>我的完整回答</summary><p>{{ turns[turn.ordinal].answer }}</p></details>
        <blockquote>{{ turn.quote }}</blockquote>
        <div class="mini-scores"><span v-for="[key, name] in dimensions" :key="key">{{ name }} <b>{{ turn.scores[key] }}</b></span></div>
        <dl class="feedback-text">
          <dt class="strength">亮点</dt><dd>{{ turn.strength }}</dd>
          <dt class="gap">待补充</dt><dd>{{ turn.gap }}</dd>
          <dt>改进建议</dt><dd>{{ turn.advice }}</dd>
        </dl>
        <details v-if="turn.decision?.action" class="explain">
          <summary>面试官的判断 · {{ actions[turn.decision.action] }}</summary>
          <p>{{ turn.decision.reason }}</p>
          <p v-if="turn.decision.covered.length">已覆盖 · {{ turn.decision.covered.join('、') }}</p>
          <p v-if="turn.decision.missing.length">还可补充 · {{ turn.decision.missing.join('、') }}</p>
          <p class="hint">{{ turn.decision.tools.map(t => tools[t] || t).join(' / ') }} · {{ turn.decision.elapsedMs }} ms</p>
        </details>
        <details class="explain" v-for="doc in turn.references" :key="doc.id"><summary>参考回答 · {{ doc.id }} {{ doc.title }}</summary>
          <p class="knowledge-copy">{{ doc.content }}</p>
        </details>
        <div v-if="turn.references.length" class="references">
          <span>知识库依据</span>
          <template v-for="doc in turn.references" :key="doc.id">
            <a v-if="doc.source.startsWith('https://')" class="tag" :href="doc.source" target="_blank" rel="noopener noreferrer">{{ doc.id }} · {{ doc.title }}</a>
            <span v-else class="tag">{{ doc.id }} · {{ doc.title }}</span>
          </template>
        </div>
      </div>
    </details>
    </article>
  </section>
  <section v-if="report.plan.length" class="page-section" aria-labelledby="plan-heading">
    <div class="section-heading"><h2 id="plan-heading">接下来的练习</h2></div>
    <article v-for="plan in report.plan" :key="plan.topic" class="panel plan-card">
      <div>
        <h3>{{ plan.topic }}</h3>
        <p class="plan-score">近 {{ plan.attempts }} 场平均 {{ plan.averageScore }} 分</p>
        <p>{{ plan.task }}</p>
        <a v-if="plan.resource.source.startsWith('https://')" class="text-link" :href="plan.resource.source" target="_blank" rel="noopener noreferrer">复习资料 <Icon name="external" :size="15" /></a>
      </div>
      <button class="secondary" type="button" :disabled="starting" @click="$emit('practice', { topic: plan.topic })">专项复练 <Icon name="arrow" :size="16" /></button>
    </article>
  </section>
</template>
