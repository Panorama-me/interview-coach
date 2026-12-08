<script setup>
import Icon from '../Icon.vue'
import { dimensions, emotions } from '../interview'

defineProps({ report: Object, turns: Array, starting: Boolean })
defineEmits(['practice'])
</script>

<template>
  <div class="report-overview">
    <section class="panel score-summary">
      <h2>综合得分</h2>
      <p class="big-score">{{ report.totalScore }} <small>/ 100</small></p>
      <p>{{ report.summary }}</p>
    </section>
    <section class="panel score-dimensions" aria-label="能力维度">
      <h2>能力维度</h2>
      <div v-for="([key, name], n) in dimensions" :key="key" class="score-row">
        <span>{{ name }} <small>{{ report.weights[n] }}%</small></span>
        <div class="score-track" aria-hidden="true"><span :style="{ width: report.scores[key] + '%' }"></span></div>
        <strong>{{ report.scores[key] }}</strong>
      </div>
    </section>
  </div>

  <section class="panel compact speech-report">
    <h2>语音表达</h2>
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
    <details v-for="turn in report.turns" :key="turn.ordinal" class="panel detail-row feedback">
      <summary>
        <span><span class="tag">{{ turn.topic }}</span>{{ turn.prompt }}</span>
        <span class="detail-score"><strong>{{ turn.weightedScore }} 分</strong><Icon name="chevron" :size="18" /></span>
      </summary>
      <div class="detail-body">
        <blockquote>{{ turn.quote }}</blockquote>
        <div class="mini-scores"><span v-for="[key, name] in dimensions" :key="key">{{ name }} <b>{{ turn.scores[key] }}</b></span></div>
        <dl class="feedback-text">
          <dt>亮点</dt><dd>{{ turn.strength }}</dd>
          <dt>待补充</dt><dd>{{ turn.gap }}</dd>
          <dt>改进建议</dt><dd>{{ turn.advice }}</dd>
        </dl>
        <div v-if="turn.references.length" class="references">
          <span>知识库依据</span>
          <template v-for="doc in turn.references" :key="doc.id">
            <a v-if="doc.source.startsWith('https://')" class="tag" :href="doc.source" target="_blank" rel="noopener noreferrer">{{ doc.id }} · {{ doc.title }}</a>
            <span v-else class="tag">{{ doc.id }} · {{ doc.title }}</span>
          </template>
        </div>
      </div>
    </details>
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
      <button class="secondary" type="button" :disabled="starting" @click="$emit('practice', plan.topic)">专项复练 <Icon name="arrow" :size="16" /></button>
    </article>
  </section>
</template>
