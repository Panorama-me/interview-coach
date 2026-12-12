<script setup>
import { computed, onMounted, ref } from 'vue'
import Icon from '../Icon.vue'
import RecordList from '../RecordList.vue'
import { api } from '../api'
import landscape from '../assets/valley.svg'
import server from '../assets/server.svg'
import browser from '../assets/browser.svg'

const props = defineProps({ roles: Array, configured: Boolean, starting: Boolean })
const emit = defineEmits(['start'])
const today = new Intl.DateTimeFormat('zh-CN', { month: 'long', day: 'numeric', weekday: 'long' }).format(new Date())
const recent = ref([])
const stats = ref(null)
const ongoing = ref(null)
const focus = ref(null)
const historyFailed = ref(false)
const bank = ref([])
const drawRole = ref('java')
const card = ref(null)
const picker = ref()
const featured = computed(() => ['J01','W02','J11'].map(id => bank.value.find(d => d.id === id)).filter(Boolean))
const loadError = ref(false)
const loading = ref(true)

async function loadBank() {
  loadError.value = false
  try {
    const sets = await Promise.all(props.roles.map(async role => {
      const docs = await api('/knowledge/' + role.id)
      return docs.map(d => ({ id: d.id, topic: d.title, role: role.id, prompt: d.content.split('\n')[0].replace(/^面试题：/, '') }))
    }))
    bank.value = sets.flat()
  } catch {
    loadError.value = true
  }
}

function draw(role) {
  drawRole.value = role
  const choices = bank.value.filter(d => d.role === role && d.id !== card.value?.id)
  card.value = choices[Math.floor(Math.random() * choices.length)]
}
async function openPicker() {
  if (!picker.value.open) picker.value.showModal()
  if (!bank.value.length) await loadBank()
  if (bank.value.length) draw(drawRole.value)
}
function practice(doc) {
  if (picker.value.open) picker.value.close()
  emit('start', doc.role, doc.topic, { questionId: doc.id })
}

onMounted(async () => {
  loadBank()
  try {
    const rows = await api('/sessions')
    recent.value = rows.slice(0, 3)
    ongoing.value = rows.find(r => r.status === 'ACTIVE')
    const done = rows.filter(r => r.status === 'COMPLETE')
    drawRole.value = rows[0]?.role || 'java'
    if (done.length) {
      const role = done[0].role
      const week = done.filter(r => Date.now() - Date.parse(r.createdAt) < 7 * 86400000)
      stats.value = { count: week.length, last: done[0].score, role }
      focus.value = (await api('/profile/' + role)).skills[0]
    }
  } catch {
    historyFailed.value = true
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <section class="hero" aria-labelledby="home-heading">
    <img :src="landscape" alt="" class="panorama" fetchpriority="high">
    <div class="hero-copy">
      <p class="dateline"><Icon name="calendar" :size="16" />{{ today.replace('星期','　星期') }}</p>
      <h1 id="home-heading">今天，练一场<span>面试<svg viewBox="0 0 100 11" aria-hidden="true"><path d="M2 8Q43 -3 97 5Q100 7 97 8Q48 4 5 11Z" fill="#e8a952"/></svg></span></h1>
      <p v-if="stats">近七天已完成 {{ stats.count }} 场面试，上次得分 {{ stats.last }} 分。</p>
      <p v-else>在真实的技术问答中，练习思路与表达。</p>
      <div class="hero-actions">
        <a class="primary" v-if="ongoing" :href="'#session/' + ongoing.id">继续上次面试 <Icon name="arrow" :size="18" /></a>
        <button v-else class="primary" type="button" :disabled="starting" @click="openPicker"><Icon name="dice" :size="19" />随机练一题</button>
        <button v-if="ongoing" class="bare text-link" type="button" @click="openPicker">随机练一题</button>
        <button v-else-if="focus" type="button" :disabled="starting" class="bare text-link" @click="emit('start', stats.role, focus.topic)">复练{{ focus.topic }} <Icon name="arrow" :size="16" /></button>
      </div>
    </div>
  </section>

  <section class="page-section" aria-labelledby="roles-heading">
    <div class="section-heading">
      <h2 id="roles-heading">选择面试岗位</h2>
      <a class="minor-link" href="#library">浏览题库 <Icon name="right" :size="15"/></a>
    </div>
    <div v-if="!configured" class="notice" role="status">
      <Icon name="info" :size="18" />配置百炼 API Key 后即可开始面试。
    </div>
    <div class="role-grid">
      <a v-for="role in roles" :key="role.id" class="role-start role-card" :class="role.id" :href="'#prepare/' + role.id">
        <img class="role-art" :src="role.id === 'java' ? server : browser" alt="">
        <h3>{{ role.name }}开发</h3>
        <p>{{ role.description }}</p>
        <ul class="stack-list" aria-label="技术栈"><li v-for="name in role.stack" :key="name">{{ name }}</li></ul>
        <span class="role-action">开始面试 <Icon name="arrow" :size="18" /></span>
      </a>
    </div>
  </section>

  <section v-if="recent.length || historyFailed" class="page-section">
    <div class="section-heading"><h2>最近练习</h2><a class="minor-link" href="#history">全部记录 <Icon name="right" :size="15"/></a></div>
    <RecordList v-if="recent.length" :entries="recent" :roles="roles" />
    <p v-else class="hint">暂时无法载入练习记录。</p>
  </section>
  <section v-else-if="!loading && featured.length" class="page-section">
    <div class="section-heading"><h2>精选练习题</h2><span class="hint">单题练习</span></div>
    <div class="record-list">
      <button v-for="item in featured" :key="item.id" class="record-row pick-row" :class="item.role" :disabled="starting || !configured" @click="practice(item)">
        <span class="tag">{{ item.topic }}</span><span>{{ item.prompt }}</span>
        <Icon name="right" :size="18"/>
      </button>
    </div>
  </section>

  <dialog ref="picker" aria-labelledby="draw-heading">
    <div class="section-heading"><h2 id="draw-heading">随机练一题</h2>
      <button class="bare" aria-label="关闭" @click="picker.close()"><Icon name="close"/></button>
    </div>
    <div class="tabs">
      <button v-for="role in roles" :key="role.id" :disabled="!bank.length" :aria-pressed="drawRole === role.id" @click="draw(role.id)">{{ role.name }}</button>
    </div>
    <template v-if="card">
      <section class="drawn" :key="card.id"><span class="hint">{{ card.id }}　{{ card.topic }}</span><h3>{{ card.prompt }}</h3></section>
      <p class="notice" v-if="!configured">配置百炼 API Key 后即可开始练习。</p>
      <div class="detail-actions">
        <button class="text-link bare" @click="draw(drawRole)"><Icon name="refresh" :size="17"/>换一题</button>
        <button class="primary" :disabled="starting || !configured" @click="practice(card)">开始练习 <Icon name="arrow" :size="18"/></button>
      </div>
    </template>
    <p v-else-if="loadError" class="notice">题库加载失败 <button class="bare text-link" @click="openPicker">重试</button></p>
    <p v-else class="empty">正在抽取题目…</p>
  </dialog>
</template>
