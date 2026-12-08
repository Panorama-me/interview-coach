<script setup>
import { computed, onMounted, ref } from 'vue'
import GrowthChart from '../GrowthChart.vue'
import RecordList from '../RecordList.vue'
import Icon from '../Icon.vue'
import { api } from '../api'
import { dimensions } from '../interview'

const props = defineProps({ roles: Array })
const entries = ref([])
const role = ref(props.roles[0]?.id || '')
const dimension = ref('total')
const loading = ref(true)
const error = ref('')

const completed = computed(() => entries.value
  .filter(entry => entry.status === 'COMPLETE' && entry.role === role.value)
  .reverse())

onMounted(async () => {
  try {
    entries.value = await api('/sessions')
  } catch (failure) {
    error.value = failure.message
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div class="page-heading">
    <h1>练习记录</h1>
    <p>查看同一岗位的评分变化，或继续上次的面试。</p>
  </div>

  <div v-if="error" class="notice" role="alert"><Icon name="info" :size="18" />{{ error }}</div>
  <section class="panel chart-panel" aria-labelledby="growth-heading">
    <div class="section-heading">
      <h2 id="growth-heading">能力成长</h2>
      <select v-model="dimension" aria-label="趋势维度">
        <option value="total">综合得分</option>
        <option v-for="[key, name] in dimensions" :key="key" :value="key">{{ name }}</option>
      </select>
    </div>
    <div class="tabs" aria-label="趋势岗位">
      <button v-for="item in roles" :key="item.id" type="button" :aria-pressed="role === item.id"
              @click="role = item.id">{{ item.name }}</button>
    </div>
    <p v-if="loading" class="empty-chart" role="status">正在载入练习记录…</p>
    <GrowthChart v-else-if="!error" :entries="completed" :dimension="dimension" />
  </section>

  <section class="page-section" aria-labelledby="history-heading">
    <div class="section-heading"><h2 id="history-heading">全部记录</h2></div>
    <RecordList v-if="entries.length" :entries="entries" :roles="roles" />
    <p v-else-if="!loading && !error" class="panel empty">还没有练习记录。<a class="text-link" href="#home">开始第一次面试 <Icon name="arrow" :size="16" /></a></p>
  </section>
</template>
