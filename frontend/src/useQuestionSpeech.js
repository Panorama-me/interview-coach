import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { api } from './api'

export function useQuestionSpeech(session) {
  const audio = new Audio()
  const state = ref('idle')
  const error = ref('')
  const autoplay = ref(true)
  const sources = new Map()
  const questionKey = computed(() => session.value.status === 'ACTIVE'
    ? session.value.id + '/' + session.value.version : null)
  let playback

  function stop() {
    playback?.abort()
    playback = null
    audio.pause()
    state.value = 'idle'
  }

  async function playQuestion() {
    const round = session.value
    const key = questionKey.value
    if (!key) return

    stop()
    error.value = ''
    state.value = 'loading'
    const controller = new AbortController()
    const { signal } = controller
    const current = () => !signal.aborted && key === questionKey.value
    playback = controller

    try {
      const url = sources.get(key) ?? (await api(
        '/sessions/' + round.id + '/speech?version=' + round.version,
        { method: 'POST', signal },
      )).url
      if (!current()) return
      sources.set(key, url)

      // Use one media element. After an autoplay block, the cached URL lets
      // the user's click call play() without waiting for another request.
      if (audio.getAttribute('src') !== url) audio.src = url
      else audio.currentTime = 0

      audio.addEventListener('playing', () => { state.value = 'playing' }, { signal })
      audio.addEventListener('waiting', () => { state.value = 'loading' }, { signal })
      audio.addEventListener('ended', stop, { signal })
      audio.addEventListener('error', () => {
        sources.delete(key)
        stop()
        error.value = '语音暂时无法播放，可以重试。'
      }, { signal })

      await audio.play()
    } catch (failure) {
      if (!current()) return
      stop()
      if (failure.name === 'NotAllowedError') {
        state.value = 'blocked'
      } else {
        sources.delete(key)
        error.value = failure.message
      }
    }
  }

  function togglePlayback() {
    if (state.value === 'loading' || state.value === 'playing') stop()
    else playQuestion()
  }

  function toggleAutoplay() {
    autoplay.value = !autoplay.value
    if (autoplay.value) playQuestion()
    else stop()
  }

  watch(questionKey, key => {
    if (autoplay.value && key) {
      playQuestion()
    } else {
      stop()
      error.value = ''
    }
  }, { immediate: true })

  onBeforeUnmount(() => {
    stop()
    audio.removeAttribute('src')
    audio.load()
  })

  return { autoplay, state, error, stop, togglePlayback, toggleAutoplay }
}
