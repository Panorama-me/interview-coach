import { onBeforeUnmount, ref } from 'vue'
import { preview } from './live'
import { api } from './api'
import { toMonoWave } from './audio'

export function useInterviewAudio(session, setDraft, showError) {
  const transcript = ref(null)
  const pendingAudio = ref(null)
  const recording = ref(false)
  const openingMicrophone = ref(false)
  const transcribing = ref(false)
  const elapsed = ref(0)
  const caption = ref('')
  let stopPreview, capture, timer, microphone
  let disposed = false

  function sameRound(round) {
    const current = session.value
    return !disposed && current?.id === round.id && current.version === round.version
  }

  function reset() {
    transcript.value = null
    pendingAudio.value = null
  }

  async function sendAudio(round, wav) {
    const audio = new FormData()
    audio.append('audio', wav, 'answer.wav')
    const result = await api('/sessions/' + round.id + '/transcribe?version=' + round.version, { method: 'POST', body: audio })
    if (!sameRound(round)) return
    transcript.value = result
    pendingAudio.value = null
    setDraft(result.transcript)
  }

  async function transcribe(round, input) {
    transcribing.value = true
    showError('')
    try {
      const wav = pendingAudio.value || await toMonoWave(input)
      if (!sameRound(round)) return
      pendingAudio.value = wav
      await sendAudio(round, wav)
    } catch (failure) {
      if (sameRound(round)) {
        showError(pendingAudio.value ? failure.message : '无法读取录音，请重新录制或改用文字回答。')
      }
    } finally {
      if (!disposed) transcribing.value = false
    }
  }

  async function toggleRecording() {
    if (recording.value) {
      capture?.stop()
      return
    }
    if (openingMicrophone.value || transcribing.value) return
    const round = session.value
    showError('')
    openingMicrophone.value = true
    let stream
    try {
      stream = await navigator.mediaDevices.getUserMedia({ audio: true })
      if (!sameRound(round)) {
        stream.getTracks().forEach(track => track.stop())
        return
      }
      microphone = stream
      const chunks = []
      const recorder = new MediaRecorder(stream)
      recorder.ondataavailable = event => {
        if (event.data.size) chunks.push(event.data)
      }
      recorder.onstop = () => {
        stopPreview?.()
        clearInterval(timer)
        stream.getTracks().forEach(track => track.stop())
        if (microphone === stream) microphone = null
        capture = null
        recording.value = false
        if (sameRound(round)) {
          transcribe(round, new Blob(chunks, { type: recorder.mimeType }))
        }
      }
      capture = recorder
      recorder.start()
      transcript.value = null
      stopPreview = preview(stream, round, text => { caption.value = text })
      pendingAudio.value = null
      recordStart()
    } catch {
      stream?.getTracks().forEach(track => track.stop())
      if (sameRound(round)) showError('无法使用麦克风，请检查浏览器权限，或改用文字作答。')
    } finally {
      if (!disposed) openingMicrophone.value = false
    }
  }

  function recordStart() {
    elapsed.value = 0
    recording.value = true
    timer = setInterval(() => {
      elapsed.value++
      if (elapsed.value >= 89 && capture?.state === 'recording') capture.stop()
    }, 1000)
  }

  onBeforeUnmount(() => {
    disposed = true
    stopPreview?.()
    clearInterval(timer)
    if (capture?.state === 'recording') capture.stop()
    microphone?.getTracks().forEach(track => track.stop())
  })

  return {
    caption, transcript, pendingAudio, recording, openingMicrophone, transcribing, elapsed,
    reset, toggleRecording, retry: () => transcribe(session.value),
  }
}
