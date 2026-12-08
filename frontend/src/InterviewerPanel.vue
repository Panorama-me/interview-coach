<script setup>
import { computed } from 'vue'
import portrait from './assets/interviewer.webp'

const props = defineProps({ state: String, recording: Boolean })
const mood = computed(() => props.recording ? 'listening' : props.state)
const caption = computed(() => ({
  listening: '正在听你回答',
  loading: '正在准备播报',
  playing: '正在播报题目',
  blocked: '等待开启语音',
  idle: '等待你的回答',
})[mood.value])
</script>

<template>
  <section class="panel interviewer-panel" :data-state="mood" aria-label="虚拟面试官">
    <div class="interviewer-stage" aria-hidden="true">
      <img class="interviewer-portrait" :src="portrait" alt="" width="563" height="704" />
    </div>
    <div class="interviewer-caption">
      <h2>虚拟面试官</h2>
      <p class="interviewer-status" role="status">
        <span class="voice-meter" aria-hidden="true"><i></i><i></i><i></i></span>
        {{ caption }}
      </p>
    </div>
  </section>
</template>
