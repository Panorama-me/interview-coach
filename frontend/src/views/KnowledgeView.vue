<script setup>
import { computed, onMounted, ref } from 'vue'
import Icon from '../Icon.vue'
import { api, post } from '../api'

const props = defineProps({ roles: Array, starting: Boolean })
defineEmits(['start'])

const role = ref(props.roles[0]?.id || '')
const documents = ref([])
const search = ref('')
const state = ref(null)
const loading = ref(false)
const indexing = ref(false)
const loadError = ref('')
const indexError = ref('')
let request = 0

const filtered = computed(() => {
  const query = search.value.trim().toLowerCase()
  return documents.value.filter(doc => (doc.title + ' ' + doc.content).toLowerCase().includes(query))
})

async function loadRole(id) {
  const current = ++request
  role.value = id
  documents.value = []
  loadError.value = ''
  loading.value = true
  try {
    const result = await api('/knowledge/' + id)
    if (current === request) documents.value = result
  } catch (failure) {
    if (current === request) loadError.value = failure.message
  } finally {
    if (current === request) loading.value = false
  }
}

async function loadIndex() {
  try {
    state.value = await api('/status')
  } catch (failure) {
    indexError.value = failure.message
  }
}

async function rebuild() {
  indexing.value = true
  indexError.value = ''
  try {
    await post('/knowledge/index')
    await loadIndex()
  } catch (failure) {
    indexError.value = failure.message
  } finally {
    indexing.value = false
  }
}

onMounted(() => {
  if (role.value) loadRole(role.value)
  loadIndex()
})
</script>

<template>
  <div class="page-heading"><h1>岗位知识库</h1><p>按考点查阅评分要点和参考回答，也可以直接做专项练习。</p></div>
  <div class="library-toolbar">
    <div class="tabs" aria-label="知识库岗位">
      <button v-for="item in roles" :key="item.id" type="button" :aria-pressed="role === item.id"
              @click="loadRole(item.id)">{{ item.name }}</button>
    </div>
    <label class="search"><Icon name="search" :size="19" /><input v-model="search" placeholder="搜索考点" aria-label="搜索考点" /></label>
  </div>

  <div v-if="loadError" class="notice" role="alert"><Icon name="info" :size="18" />{{ loadError }}</div>
  <p v-else-if="loading" class="panel empty" role="status">正在载入考点…</p>
  <p v-else-if="!filtered.length" class="panel empty">没有找到符合条件的考点。</p>
  <details v-for="doc in filtered" :key="doc.id" class="panel detail-row">
    <summary><span><span class="tag doc-id">{{ doc.id }}</span>{{ doc.title }}</span><Icon name="chevron" :size="18" /></summary>
    <div class="detail-body">
      <p class="knowledge-copy">{{ doc.content }}</p>
      <div class="detail-actions">
        <a v-if="doc.source.startsWith('https://')" class="text-link" :href="doc.source" target="_blank" rel="noopener noreferrer">查看参考资料 <Icon name="external" :size="15" /></a>
        <span v-else class="text-muted">{{ doc.source }}</span>
        <button class="secondary" type="button" :disabled="starting" @click="$emit('start', role, doc.title)">
          练习这个考点 <Icon name="arrow" :size="16" />
        </button>
      </div>
    </div>
  </details>

  <details v-if="state || indexError" class="index-details">
    <summary>检索索引</summary>
    <div v-if="state" class="detail-actions">
      <span>已向量化 {{ state.index.indexed }} / {{ state.index.documents }} 条</span>
      <button class="text-link bare" type="button" :disabled="indexing || !state.modelConfigured" @click="rebuild">
        <Icon name="refresh" :size="16" />{{ indexing ? '正在更新…' : '更新索引' }}
      </button>
    </div>
    <p v-if="indexError || state?.index.error" role="alert">{{ indexError || state.index.error }}</p>
  </details>
</template>
