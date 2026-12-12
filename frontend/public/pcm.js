class PcmWriter extends AudioWorkletProcessor {
  samples = new Int16Array(1600)
  index = 0
  process(inputs) {
    for (const x of inputs[0]?.[0] || []) {
      this.samples[this.index++] = Math.min(1, Math.max(-1, x)) * 32767
      if (this.index === this.samples.length) {
        this.port.postMessage(this.samples.buffer)
        this.index = 0
      }
    }
    return true
  }
}
registerProcessor('pcm-writer', PcmWriter)
