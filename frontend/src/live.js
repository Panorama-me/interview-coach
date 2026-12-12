// Preview is optional. The original MediaRecorder still produces the final WAV.
export function preview(stream, round, display) {
  let context, socket, writer, closed = false, ready = false, final = ''
  const pending = []
  const timeout = setTimeout(fallback, 8500)
  function stop() {
    if (closed) return
    closed = true
    clearTimeout(timeout)
    writer?.disconnect()
    context?.close()
    socket?.close()
  }
  function fallback() {
    if (!closed) display('实时字幕不可用，结束录音后会整段转写。')
    stop()
  }
  async function open() {
    display('正在连接实时字幕…')
    context = new AudioContext({ sampleRate: 16000 })
    await context.audioWorklet.addModule('/pcm.js')
    if (closed) return
    const protocol = location.protocol === 'https:' ? 'wss:' : 'ws:'
    socket = new WebSocket(protocol + '//' + location.host + '/api/live/' + round.id + '?version=' + round.version)
    socket.onclose = fallback
    socket.onmessage = ({ data }) => {
      if (closed) return
      const { type, text } = JSON.parse(data)
      if (type === 'ready') {
        clearTimeout(timeout)
        ready = true
        for (const buffer of pending.splice(0)) socket.send(buffer)
        display('正在听，请开始回答…')
      } else {
        if (type === 'final') final += text
        display(final + (type === 'partial' ? text : ''))
      }
    }
    writer = new AudioWorkletNode(context, 'pcm-writer')
    writer.port.onmessage = ({ data }) => {
      if (closed) return
      if (!ready) pending.push(data)
      else if (socket.readyState === WebSocket.OPEN) socket.send(data)
    }
    context.createMediaStreamSource(stream).connect(writer).connect(context.destination)
    await context.resume()
  }
  open().catch(fallback)
  return stop
}
