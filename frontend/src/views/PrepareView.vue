<script setup>
import { onMounted, onBeforeUnmount, reactive, ref } from 'vue'
import { api, post } from '../api'
import server from '../assets/server.svg'
import browser from '../assets/browser.svg'
import Icon from '../Icon.vue'
const props = defineProps({ role: Object, starting: Boolean, configured: Boolean })
const emit = defineEmits(['start'])
const settings = reactive({ mode: '自适应', style: '严谨', input: '混合', difficulty: '自适应', minutes: 20, resume: '' })
const modes = [
  ['自适应', '优先练习以往的薄弱考点。', 'tune'],
  ['标准', '场景、技术、项目、行为各一道。', 'grid'],
  ['专项', '选一个考点，集中练习一道题。', 'target'],
  ['压力', '短问快答，重点核实你的判断依据。', 'bolt'],
]
const profile = ref({ topics: [], skills: [] })
const topic = ref('')
const message = ref('')
const checking = ref(false)
const player = new Audio()
let disposed = false
onMounted(async () => {
  try {
    profile.value = await api('/profile/' + props.role.id)
    topic.value = profile.value.skills[0]?.topic || profile.value.topics[0]
  } catch (e) { message.value = e.message }
})
onBeforeUnmount(() => { disposed = true; player.pause() })
async function check(mic) {
  checking.value = true
  player.pause()
  message.value = mic ? '请允许浏览器使用麦克风。' : '正在准备试听…'
  try {
    if (mic) {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true })
      message.value = '麦克风已连接 · ' + stream.getAudioTracks()[0].label
      stream.getTracks().forEach(track => track.stop())
    } else {
      if (!player.src) player.src = (await post('/voice-test')).url
      if (disposed) return
      player.currentTime = 0
      await player.play()
      message.value = '正在播放示例语音。'
      player.onended = () => { message.value = '试听结束。' }
    }
  } catch (e) {
    message.value = mic ? '无法使用麦克风，请检查权限或选择文字作答。' : e.message
  } finally { checking.value = false }
}
function begin() {
  emit('start', props.role.id, settings.mode === '专项' ? topic.value : undefined, settings)
}
</script>

<template>
  <a href="#home" class="back text-link"><Icon name="back" :size="16" />重新选择岗位</a>
  <div class="page-heading prep-title"><h1>面试准备</h1><span class="tag">{{ role.name }}开发</span></div>
  <form class="prepare" @submit.prevent="begin">
    <section class="panel setup">
      <h2><span class="step">01</span>选择面试模式</h2>
      <div class="mode-grid">
        <button v-for="[name, note, icon] in modes" :key="name" :aria-pressed="settings.mode === name" type="button" @click="settings.mode = name">
          <Icon :name="icon" :size="22"/><strong>{{ name }}</strong>
          <i><Icon name="check" :size="13"/></i><span>{{ note }}</span>
        </button>
      </div>
      <label v-if="settings.mode === '专项'">练习考点<select v-model="topic" required>
        <option v-for="item in profile.topics" :key="item">{{ item }}</option>
      </select></label>
      <h2 class="divider"><span class="step">02</span>调整面试设置</h2>
      <div class="mode-grid">
        <label>难度偏好<select v-model="settings.difficulty"><option v-for="item in ['自适应','基础','进阶','困难']" :key="item">{{ item }}</option></select></label>
        <label>面试时长<select v-model="settings.minutes"><option v-for="item in [10,20,30]" :key="item" :value="item">{{ item }} 分钟</option></select></label>
        <label>提问风格<select :value="settings.mode === '压力' ? '压力' : settings.style" :disabled="settings.mode === '压力'" @change="settings.style = $event.target.value">
          <option v-for="item in ['严谨','温和','压力']" :key="item">{{ item }}</option></select></label>
        <label>作答方式<select v-model="settings.input"><option>混合</option><option>文字</option><option>语音</option></select></label>
      </div>
      <h2 class="divider"><span class="step">03</span>项目经历 <small>选填</small></h2>
      <label><textarea aria-label="简历中的项目经历" v-model.trim="settings.resume" rows="4" maxlength="3000"
         placeholder="贴一段经历，例如负责的模块、具体难点和验证结果。面试官会据此安排项目追问。"></textarea></label>
      <p class="hint">请先去除个人信息。项目经历将交给百炼提取考点，本地只保存项目摘要和匹配项。</p>
    </section>
    <aside>
      <section class="panel setup docket">
        <div class="docket-role" :class="role.id">
          <div><span class="hint">本场面试</span><h2>{{ role.name }}开发</h2></div>
          <img :src="role.id === 'java' ? server : browser" alt="">
        </div>
        <dl class="rubric">
          <div><dt>面试模式</dt><dd>{{ settings.mode }} · {{ settings.mode === '专项' ? '1 道主问题' : '4 道主问题' }}</dd></div>
          <div><dt>时间限制</dt><dd>{{ settings.minutes }} 分钟</dd></div>
          <div><dt>作答方式</dt><dd>{{ settings.input === '混合' ? '语音和文字' : settings.input }}</dd></div>
        </dl>
        <p v-if="profile.skills.length" class="hint">建议复习「{{ profile.skills[0].topic }}」，历史均分 {{ profile.skills[0].average }}。</p>
        <p class="hint">每题最多追问一次。计时从进入面试开始，到时提交当前回答即结束。题目默认自动播报，可手动关闭。</p>
        <div class="start-bar">
          <span>{{ settings.mode }} · {{ settings.minutes }} 分钟</span>
          <button class="primary" :disabled="starting || !configured || (settings.mode === '专项' && !topic)">{{ starting ? '正在安排题目…' : '进入面试' }} <Icon name="arrow" :size="17" /></button>
        </div>
        <p v-if="!configured">请先配置百炼 API Key。</p>
      </section>
      <section class="panel setup">
        <h2>设备检查</h2>
        <div class="device-row">
        <button type="button" class="secondary" :disabled="checking" @click="check(true)"><Icon name="mic" :size="17" />检查麦克风</button>
        <button type="button" class="secondary" :disabled="checking || !configured" @click="check(false)"><Icon name="volume" :size="17" />试听面试官</button>
        </div>
        <p role="status" class="hint">{{ message || '试听和录音转写会使用百炼语音服务。' }}</p>
      </section>
    </aside>
  </form>
</template>
