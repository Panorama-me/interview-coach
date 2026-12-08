<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import Icon from './Icon.vue'
import HomeView from './views/HomeView.vue'
import SessionView from './views/SessionView.vue'
import HistoryView from './views/HistoryView.vue'
import KnowledgeView from './views/KnowledgeView.vue'
import { api, post } from './api'

const navigation = [
  { id: 'home', label: '模拟面试', icon: 'home' },
  { id: 'history', label: '练习记录', icon: 'trend' },
  { id: 'library', label: '岗位知识库', icon: 'book' },
]

function currentRoute() {
  const [page, id] = location.hash.slice(1).split('/')
  if (page === 'session' && id) return { page, id }
  return { page: navigation.some(item => item.id === page) ? page : 'home' }
}

const route = ref(currentRoute())
const roles = ref([])
const ready = ref(false)
const configured = ref(false)
const starting = ref(false)
const error = ref('')
const activePage = computed(() => route.value.page === 'session' ? 'home' : route.value.page)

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

async function startInterview(role, topic) {
  if (starting.value) return
  starting.value = true
  error.value = ''
  try {
    const session = await post('/sessions', { role, topic })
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
        <span class="brand-icon"><Icon name="conversation" :size="22" /></span>
        <span>面试练习室</span>
      </a>
      <nav class="main-nav" aria-label="主导航">
        <a v-for="item in navigation" :key="item.id" :href="'#' + item.id"
           :aria-current="activePage === item.id ? 'page' : undefined">
          <Icon :name="item.icon" :size="17" />{{ item.label }}
        </a>
      </nav>
    </div>
  </header>

  <main class="content">
    <div v-if="error" class="notice" role="alert">
      <Icon name="info" :size="18" />{{ error }}
      <button v-if="!ready" type="button" class="text-link bare" @click="initialize">重新连接</button>
      <button v-else type="button" class="bare dismiss" aria-label="关闭提示" @click="error = ''">×</button>
    </div>
    <p v-if="!ready && !error" class="panel empty" role="status">正在载入工作台…</p>
    <template v-if="ready">
      <HomeView v-if="route.page === 'home'" :roles="roles" :configured="configured"
                :starting="starting" @start="startInterview" />
      <SessionView v-else-if="route.page === 'session'" :key="route.id" :id="route.id" :roles="roles"
                   :starting="starting" @start="startInterview" />
      <HistoryView v-else-if="route.page === 'history'" :roles="roles" />
      <KnowledgeView v-else :roles="roles" :starting="starting" @start="startInterview" />
    </template>
  </main>
</template>
