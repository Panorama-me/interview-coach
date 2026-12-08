<script setup>
import { computed } from 'vue'
const props = defineProps({ entries: { type: Array, required: true }, dimension: String })
const values = computed(() => props.entries.slice(-10).map(item =>
  props.dimension === 'total' ? item.score : item.scores?.[props.dimension] ?? 0))
const points = computed(() => values.value.map((score, i) => ({
  x: values.value.length === 1 ? 350 : 52 + 596 * i / (values.value.length - 1),
  y: 18 + (100 - score) * 1.62,
  score,
})))
const line = computed(() => points.value.map(p => p.x + ',' + p.y).join(' '))
</script>

<template>
  <div v-if="!points.length" class="empty-chart">完成一场该岗位面试后，成长趋势会显示在这里。</div>
  <svg v-else viewBox="0 0 680 222" class="growth-chart" role="img" aria-label="最近十场练习评分趋势">
    <defs>
      <linearGradient id="growthFill" x1="0" x2="0" y1="0" y2="1">
        <stop offset="0%" stop-color="#b95945" stop-opacity=".3"/>
        <stop offset="100%" stop-color="#f5ddd1" stop-opacity=".07"/>
      </linearGradient>
    </defs>
    <template v-for="value in [100, 75, 50, 25, 0]" :key="value">
      <text x="38" :y="22 + (100 - value) * 1.62" text-anchor="end">{{ value }}</text>
      <path :d="'M52 ' + (18 + (100 - value)*1.62) + 'H648'" stroke="var(--line)" stroke-dasharray="4 4" />
    </template>
    <polygon v-if="points.length > 1" :points="points[0].x + ',180 ' + line + ' ' + points.at(-1).x + ',180'" fill="url(#growthFill)" />
    <polyline :points="line" fill="none" stroke="var(--accent)" stroke-width="3" stroke-linejoin="round" />
    <g v-for="(point, i) in points" :key="i">
      <circle :cx="point.x" :cy="point.y" r="4.7" fill="var(--accent)" stroke="#fff" stroke-width="2"><title>第 {{ entries.length - points.length + i + 1 }} 场 · {{ point.score }} 分</title></circle>
      <text :x="point.x" y="203" text-anchor="middle">{{ entries.length - points.length + i + 1 }}</text>
    </g>
  </svg>
</template>
