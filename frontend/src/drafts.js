const prefix = 'coach:draft:'

export function readDraft(id, version) {
  try {
    const saved = JSON.parse(sessionStorage.getItem(prefix + id))
    if (saved?.version === version && typeof saved.text === 'string') return saved.text.slice(0, 4500)
    sessionStorage.removeItem(prefix + id)
  } catch {
    // 禁用存储时仍允许正常输入和提交。
  }
  return ''
}

export function saveDraft(id, version, text) {
  try {
    if (text) sessionStorage.setItem(prefix + id, JSON.stringify({ version, text }))
    else sessionStorage.removeItem(prefix + id)
    return true
  } catch {
    return false
  }
}

export function clearDrafts() {
  try {
    for (let i = sessionStorage.length - 1; i >= 0; i--) {
      const key = sessionStorage.key(i)
      if (key?.startsWith(prefix)) sessionStorage.removeItem(key)
    }
  } catch {
    // 存储不可访问时不阻塞身份切换。
  }
}
