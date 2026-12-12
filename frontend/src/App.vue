<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import AccountMenu from './AccountMenu.vue'
import PrepareView from './views/PrepareView.vue'
import Icon from './Icon.vue'
import HomeView from './views/HomeView.vue'
import SessionView from './views/SessionView.vue'
import HistoryView from './views/HistoryView.vue'
import KnowledgeView from './views/KnowledgeView.vue'
import { api, post } from './api'

const navigation = [
  { id: 'home', label: '模拟面试', icon: 'conversation' },
  { id: 'history', label: '成长记录', icon: 'trend' },
  { id: 'library', label: '岗位知识库', icon: 'book' },
]

function currentRoute() {
  const [page, id] = location.hash.slice(1).split('/')
  if ((page === 'session' && id) || (page === 'prepare' && ['java', 'web'].includes(id))) return { page, id }
  return { page: navigation.some(item => item.id === page) ? page : 'home' }
}

const help = ref()
const route = ref(currentRoute())
const roles = ref([])
const ready = ref(false)
const configured = ref(false)
const starting = ref(false)
const error = ref('')
const activePage = computed(() => ['prepare', 'session'].includes(route.value.page) ? 'home' : route.value.page)

function updateRoute() {
  route.value = currentRoute()
  error.value = ''
  window.scrollTo(0, 0)
}

async function initialize() {
  error.value = ''
  try {
    const [status, availableRoles] = await Promise.all([api('/status'), api('/roles')])
    configured.value = status.modelConfigured
    roles.value = availableRoles
    ready.value = true
  } catch (failure) {
    error.value = failure.message
  }
}

async function startInterview(role, topic, settings = {}) {
  if (starting.value) return
  starting.value = true
  error.value = ''
  try {
    const session = await post('/sessions', { ...settings, role, topic })
    location.hash = '#session/' + session.id
  } catch (failure) {
    error.value = failure.message
  } finally {
    starting.value = false
  }
}

onMounted(() => {
  window.addEventListener('hashchange', updateRoute)
  initialize()
})
onBeforeUnmount(() => window.removeEventListener('hashchange', updateRoute))
</script>

<template>
  <header class="masthead">
    <div class="masthead-inner">
      <a href="#home" class="brand" aria-label="面试练习室首页">
        <img src="/studio.svg" width="37" height="37" alt="">
        <span>面试练习室</span>
      </a>
      <nav class="main-nav" aria-label="主导航">
        <a v-for="item in navigation" :key="item.id" :href="'#' + item.id"
           :aria-current="activePage === item.id ? 'page' : undefined">
          <Icon :name="item.icon" :size="17" />{{ item.label }}
        </a>
      </nav>
      <div class="utilities">
        <button class="bare help-button" type="button" title="练习指南" aria-label="练习指南" @click="help.showModal()"><Icon name="help" :size="21" /></button>
        <AccountMenu />
      </div>
    </div>
  </header>

  <dialog ref="help" aria-labelledby="help-title">
    <div class="section-heading"><h2 id="help-title">练习指南</h2>
      <button class="bare" aria-label="关闭指南" @click="help.close()"><Icon name="close"/></button>
    </div>
    <ol class="guide">
      <li><strong>选择练习方式</strong><p>从岗位卡片进入准备页，选择时长与面试模式。想先热身，可以随机抽一道题。</p></li>
      <li><strong>按自己的节奏回答</strong><p>可以打字，也可以录音后校对。每题最多追问一次。离开页面时计时会继续，已提交的回答自动保存。</p></li>
      <li><strong>查看反馈</strong><p>在成长记录里找回面试，查看原话和参考回答。访客和登录账户的记录分别保存。</p></li>
    </ol>
    <p class="hint">项目经历、回答和录音会发送至阿里云百炼处理，请勿提交私人或保密信息。</p>
  </dialog>
  <main class="content" :data-page="route.page">
    <div v-if="error" class="notice" role="alert">
      <Icon name="info" :size="18" />{{ error }}
      <button v-if="!ready" type="button" class="text-link bare" @click="initialize">重新连接</button>
      <button v-else type="button" class="bare dismiss" aria-label="关闭提示" @click="error = ''">×</button>
    </div>
    <p v-if="!ready && !error" class="panel empty" role="status">正在载入工作台…</p>
    <template v-if="ready">
      <HomeView v-if="route.page === 'home'" :roles="roles" :configured="configured"
                :starting="starting" @start="startInterview" />
      <PrepareView v-else-if="route.page === 'prepare'" :key="route.id" :role="roles.find(r => r.id === route.id)"
                   :configured="configured" :starting="starting" @start="startInterview" />
      <SessionView v-else-if="route.page === 'session'" :key="route.id" :id="route.id" :roles="roles"
                   :starting="starting" @start="startInterview" />
      <HistoryView v-else-if="route.page === 'history'" :roles="roles" :starting="starting" @start="startInterview" />
      <KnowledgeView v-else :roles="roles" :starting="starting" @start="startInterview" />
    </template>
  </main>
</template>
