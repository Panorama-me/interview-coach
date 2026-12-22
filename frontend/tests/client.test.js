import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { api, post } from '../src/api'
import { readDraft, saveDraft, clearDrafts } from '../src/drafts'

beforeEach(() => {
  const entries = new Map()
  vi.stubGlobal('sessionStorage', {
    setItem: (k, v) => entries.set(k, v),
    removeItem: (k) => entries.delete(k),
    getItem: (k) => entries.get(k) ?? null,
    key: (i) => [...entries.keys()][i],
    get length() {
      return entries.size
    },
  })
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('{}')))
})
afterEach(() => vi.unstubAllGlobals())

it('按 JSON 提交', async () => {
  await post('/sessions', { role: 'web' })
  expect(fetch).toHaveBeenCalledWith('/api/sessions', {
    method: 'POST',
    body: '{"role":"web"}',
    headers: { 'Content-Type': 'application/json' },
  })
})
it('上传时浏览器负责生成分隔符', async () => {
  await api('/upload', { method: 'POST', body: new FormData() })
  expect(fetch.mock.calls[0][1].headers).toEqual({})
})
it.each([
  [409, '{"message":"版本冲突"}', '版本冲突'],
  [413, 'html', '录音文件过大'],
  [500, '{}', '请求失败'],
  [200, '<html>', '格式异常'],
  [200, 'null', '格式异常'],
])('响应 %s %s', async (status, body, message) => {
  fetch.mockResolvedValue(new Response(body, { status }))
  await expect(api('/status')).rejects.toThrow(message)
})
it('本轮恢复及跨场次隔离', () => {
  saveDraft('a', 1, '草稿')
  expect(readDraft('b', 1)).toBe('')
  expect(readDraft('a', 1)).toBe('草稿')
})
it('版本变化时清除旧稿', () => {
  saveDraft('a', 1, '草稿')
  expect(readDraft('a', 2)).toBe('')
  expect(sessionStorage.length).toBe(0)
})
it('清空后不恢复', () => {
  saveDraft('a', 1, '草稿')
  saveDraft('a', 1, '')
  expect(readDraft('a', 1)).toBe('')
})
it('身份切换仅清除草稿', () => {
  sessionStorage.setItem('other', '1')
  saveDraft('a', 1, '甲')
  saveDraft('b', 1, '乙')
  clearDrafts()
  expect(sessionStorage.length).toBe(1)
  expect(sessionStorage.getItem('other')).toBe('1')
})
it('存储被禁用时可以降级', () => {
  vi.stubGlobal('sessionStorage', null)
  expect(saveDraft('a', 1, '文本')).toBe(false)
  expect(readDraft('a', 1)).toBe('')
})
