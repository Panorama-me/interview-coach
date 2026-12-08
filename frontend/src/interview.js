export const dimensions = [
  ['correctness', '技术正确性'], ['depth', '知识深度'], ['logic', '逻辑严谨性'],
  ['communication', '沟通表达'], ['fit', '岗位匹配度'],
]

export const kinds = { TECH: '技术知识', PROJECT: '项目深挖', SCENARIO: '场景分析', BEHAVIOR: '行为面试' }
export const statusNames = { ACTIVE: '进行中', QUEUED: '待评估', RUNNING: '评估中', COMPLETE: '已完成', FAILED: '待重试' }
export const emotions = { neutral: '中性', happy: '愉快', sad: '低落', angry: '激动', surprised: '惊讶', unknown: '未分类' }

const date = new Intl.DateTimeFormat('zh-CN', { dateStyle: 'medium', timeStyle: 'short' })
export const formatDate = value => date.format(new Date(value))
