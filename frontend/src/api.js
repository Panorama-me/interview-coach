export async function api(path, options = {}) {
  const headers = options.body && !(options.body instanceof FormData)
    ? { 'Content-Type': 'application/json' } : {}
  const response = await fetch('/api' + path, { ...options, headers })
  const data = await response.json().catch(() => null)
  if (!response.ok) {
    const fallback = response.status === 413 ? '录音文件过大，请缩短录制时间。' : '请求失败，请稍后重试。'
    throw new Error(data?.message || fallback)
  }
  return data
}

export function post(path, body) {
  return api(path, { method: 'POST', body: body === undefined ? undefined : JSON.stringify(body) })
}
