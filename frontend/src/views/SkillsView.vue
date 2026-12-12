<script setup>
import { computed, ref, watch } from 'vue'
import { api } from '../api'
const props = defineProps({ role: String, starting: Boolean, completed: Array })
defineEmits(['practice'])
const profile = ref(null)
const error = ref('')
const selected = ref('')
const skill = computed(() => profile.value?.skills.find(s => s.topic === selected.value))
const week = computed(() => props.completed.filter(row => Date.now() - Date.parse(row.createdAt) < 7 * 86400000))
const scores = computed(() => Object.fromEntries((profile.value?.skills || []).map(s => [s.topic, s.average])))
function level(n) {
  if (n == null) return ''
  return n < 60 ? 'low' : n < 80 ? 'mid' : 'high'
}
watch(() => props.role, async (role, _, onCleanup) => {
  let current = true
  onCleanup(() => { current = false })
  profile.value = null
  error.value = ''
  try {
    const result = await api('/profile/' + role)
    if (current) {
      profile.value = result
      selected.value = result.skills[0]?.topic || result.topics[0]
    }
  } catch (e) { if (current) error.value = e.message }
}, { immediate: true })
</script>

<template>
  <p v-if="error" role="alert">{{ error }}</p>
  <section v-if="profile" class="page-section">
    <div class="section-heading"><h2>考点掌握情况</h2><span class="hint">已练 {{ profile.skills.length }} / {{ profile.topics.length }}</span></div>
    <div class="skill-layout">
      <div>
        <div class="heatmap">
          <button v-for="topic in profile.topics" :key="topic" :aria-pressed="topic === selected"
             :class="level(scores[topic])" @click="selected = topic">{{ topic }}<strong>{{ scores[topic] ?? '—' }}</strong></button>
        </div>
        <p class="hint">各场均分 · 砖红 60 分以下，浅黄 60–79 分，青绿 80 分及以上，灰色尚未练习。</p>
      </div>
      <section class="panel setup">
        <h2>{{ selected }}</h2>
        <template v-if="skill">
          <strong>最近 {{ skill.latest }} 分 · 共 {{ skill.attempts }} 场</strong>
          <p>{{ skill.advice }}</p>
          <details open v-if="skill.previous != null">
            <summary>对比两次回答 · {{ skill.previous }} → {{ skill.latest }} 分</summary>
            <p class="hint">上次 · {{ skill.previousAnswer }}</p><p class="hint">最近 · {{ skill.recentAnswer }}</p>
          </details>
        </template>
        <p v-else class="hint">还没练过这个考点，试一次后在这里查看建议。</p>
        <button class="secondary" :disabled="starting" @click="$emit('practice', selected)">练习这个考点</button>
      </section>
    </div>
    <div class="page-section" v-if="profile.skills.length">
      <div class="section-heading"><h2>一周复练建议</h2><span class="hint">近七天已完成 {{ week.length }} 场</span></div>
      <div class="tasks">
        <article v-for="(s,i) in profile.skills.slice(0,3)" :key="s.topic" class="panel setup">
          <strong>第 {{ [1,3,6][i] }} 天 · {{ s.topic }}</strong><p>{{ s.advice }}</p>
          <button class="text-link bare" :disabled="starting" @click="$emit('practice', s.topic)">开始复练 →</button>
        </article>
      </div>
    </div>
  </section>
</template>
