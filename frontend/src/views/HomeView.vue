<script setup>
import { onMounted, ref } from 'vue'
import Icon from '../Icon.vue'
import RecordList from '../RecordList.vue'
import { api } from '../api'
import interviewPhoto from '../assets/interview.webp'

defineProps({ roles: Array, configured: Boolean, starting: Boolean })
defineEmits(['start'])

const recent = ref([])
const historyFailed = ref(false)
onMounted(async () => {
  try {
    recent.value = (await api('/sessions')).slice(0, 3)
  } catch {
    historyFailed.value = true
  }
})
</script>

<template>
  <section class="hero" aria-labelledby="home-heading">
    <div class="hero-copy">
      <h1 id="home-heading">模拟技术面试</h1>
      <p>按目标岗位练习作答，<br class="desktop-break" />从逐题反馈中找到需要补强的考点。</p>
      <div class="hero-features">
        <span><Icon name="clock" :size="17" /> 四道主问题</span>
        <span><Icon name="mic" :size="17" /> 支持语音作答</span>
      </div>
    </div>
    <img class="hero-photo" :src="interviewPhoto" alt="" width="1536" height="1024" fetchpriority="high" />
  </section>

  <section class="home-roles" aria-labelledby="roles-heading">
    <div class="section-heading"><h2 id="roles-heading">选择练习岗位</h2></div>
    <div v-if="!configured" class="notice notice-neutral" role="status">
      <Icon name="info" :size="18" />百炼 API Key 尚未配置。配置后可提交回答并生成报告。
    </div>
    <div class="role-grid">
      <article v-for="role in roles" :key="role.id" class="role-card" :class="role.id">
        <div class="role-icon"><Icon :name="role.id === 'java' ? 'code' : 'layers'" :size="23" /></div>
        <div class="role-copy">
          <h3>{{ role.name }}</h3>
          <p>{{ role.description }}</p>
          <ul class="stack-list" aria-label="技术栈">
            <li v-for="name in role.stack" :key="name">{{ name }}</li>
          </ul>
        </div>
        <button class="role-start" type="button" :disabled="starting" @click="$emit('start', role.id)">
          <span>{{ starting ? '正在创建…' : '开始面试' }}</span>
          <span class="sr-only"> — {{ role.name }}</span>
          <Icon name="arrow" :size="18" />
        </button>
      </article>
    </div>
  </section>

  <section v-if="recent.length || historyFailed" class="page-section" aria-labelledby="recent-heading">
    <div class="section-heading">
      <h2 id="recent-heading">最近练习</h2>
      <a class="text-link" href="#history">全部记录 <Icon name="arrow" :size="16" /></a>
    </div>
    <RecordList v-if="recent.length" :entries="recent" :roles="roles" />
    <p v-else class="text-muted" role="status">暂时无法载入练习记录。</p>
  </section>
</template>
