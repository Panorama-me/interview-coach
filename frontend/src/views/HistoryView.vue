<script setup>
import { computed, onMounted, ref } from 'vue'
import SkillsView from './SkillsView.vue'
import GrowthChart from '../GrowthChart.vue'
import RecordList from '../RecordList.vue'
import Icon from '../Icon.vue'
import { api } from '../api'
import { dimensions } from '../interview'

const props = defineProps({ roles: Array, starting: Boolean })
defineEmits(['start'])
const entries = ref([])
const role = ref(props.roles[0]?.id || '')
const dimension = ref('total')
const loading = ref(true)
const error = ref('')

const completed = computed(() => entries.value
  .filter(entry => entry.status === 'COMPLETE' && entry.role === role.value)
  .reverse())

const week = computed(() => completed.value.filter(r => Date.now() - Date.parse(r.createdAt) < 7 * 86400000))
const best = computed(() => completed.value.length ? Math.max(...completed.value.map(r => r.score)) : '—')
onMounted(async () => {
  try {
    entries.value = await api('/sessions')
    if (entries.value.length) role.value = entries.value[0].role
  } catch (failure) {
    error.value = failure.message
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div class="page-heading">
    <h1>成长记录</h1>
    <p>查看同一岗位的评分变化，或继续上次的面试。</p>
  </div>

  <div v-if="error" class="notice" role="alert"><Icon name="info" :size="18" />{{ error }}</div>
    <div class="tabs" aria-label="趋势岗位">
      <button v-for="item in roles" :key="item.id" type="button" :aria-pressed="role === item.id"
              @click="role = item.id">{{ item.name }}</button>
    </div>
  <div class="history-layout">
    <div class="panel highlights">
      <h2>近期表现</h2>
      <dl>
        <div><dt>上次得分</dt><dd>{{ completed.at(-1)?.score ?? '—' }}</dd></div>
        <div><dt>近期最高分</dt><dd>{{ best }}</dd></div>
        <div><dt>近七天完成</dt><dd>{{ week.length }} <small>场</small></dd></div>
      </dl>
    </div>
  <section class="panel chart-panel" aria-labelledby="growth-heading">
    <div class="section-heading">
      <h2 id="growth-heading">能力成长</h2>
      <select v-model="dimension" aria-label="趋势维度">
        <option value="total">综合得分</option>
        <option v-for="[key, name] in dimensions" :key="key" :value="key">{{ name }}</option>
      </select>
    </div>
    <p v-if="loading" class="empty-chart" role="status">正在载入练习记录…</p>
    <div v-else-if="!completed.length" class="empty-chart">
      <Icon name="trend" :size="30" /><span>完成面试后，这里会显示成绩变化。</span>
      <a class="text-link" :href="'#prepare/' + role">开始练习 <Icon name="arrow" :size="16"/></a>
    </div>
    <GrowthChart v-else-if="!error" :entries="completed" :dimension="dimension" />
  </section>

  </div>
  <SkillsView v-if="!loading" :role="role" :starting="starting" :completed="completed" @practice="$emit('start', role, $event)" />
  <section class="page-section" aria-labelledby="history-heading">
    <div class="section-heading"><h2 id="history-heading">全部记录</h2></div>
    <RecordList v-if="entries.length" :entries="entries" :roles="roles" />
    <p v-else-if="!loading && !error" class="panel empty">还没有练习记录。<a class="text-link" href="#home">开始第一次面试 <Icon name="arrow" :size="16" /></a></p>
  </section>
</template>
