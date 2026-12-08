export async function toMonoWave(blob) {
  const decoder = new AudioContext()
  let source
  try {
    source = await decoder.decodeAudioData(await blob.arrayBuffer())
  } finally {
    await decoder.close()
  }
  const rate = 16000
  const frames = Math.max(1, Math.floor(source.duration * rate))
  const renderer = new OfflineAudioContext(1, frames, rate)
  const input = renderer.createBufferSource()
  input.buffer = source
  input.connect(renderer.destination)
  input.start()
  const samples = (await renderer.startRendering()).getChannelData(0)
  const buffer = new ArrayBuffer(44 + samples.length * 2)
  const data = new DataView(buffer)
  function signature(at, text) {
    for (let i = 0; i < text.length; i++) data.setUint8(at + i, text.charCodeAt(i))
  }
  signature(0, 'RIFF')
  data.setUint32(4, buffer.byteLength - 8, true)
  signature(8, 'WAVE')
  signature(12, 'fmt ')
  data.setUint32(16, 16, true)
  data.setUint16(20, 1, true)
  data.setUint16(22, 1, true)
  data.setUint32(24, rate, true)
  data.setUint32(28, rate * 2, true)
  data.setUint16(32, 2, true)
  data.setUint16(34, 16, true)
  signature(36, 'data')
  data.setUint32(40, samples.length * 2, true)
  for (let i = 0; i < samples.length; i++) {
    const sample = Math.max(-1, Math.min(1, samples[i]))
    data.setInt16(44 + i * 2, sample * (sample < 0 ? 32768 : 32767), true)
  }
  return new Blob([buffer], { type: 'audio/wav' })
}
