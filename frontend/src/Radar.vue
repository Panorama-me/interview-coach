<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { init, use } from 'echarts/core'
import { RadarChart } from 'echarts/charts'
import { SVGRenderer } from 'echarts/renderers'
import { RadarComponent } from 'echarts/components'
import { dimensions } from './interview'
use([RadarChart, SVGRenderer, RadarComponent])

const props = defineProps({ scores: Object, previous: Object })
const root = ref()
let chart, observer
function render() {
  if (!chart) return
  chart.setOption({
    animation: false,
    color: ['#22775e', '#bd7c36'],
    radar: {
      radius: '62%', splitNumber: 4, axisNameGap: 6,
      indicator: dimensions.map(([key, label]) => ({ name: label.slice(0, 2) + ' ' + props.scores[key], max: 100 })),
      axisName: { color: '#39454d', fontSize: 12 }, splitArea: { areaStyle: { color: ['#f1f6f1', '#ffffff'] } },
      splitLine: { lineStyle: { color: '#d1e1d8' } },
    },
    series: [{ type: 'radar', symbolSize: 4, data: [props.scores, props.previous].filter(Boolean).map((scores,i) => ({
      value: dimensions.map(([key]) => scores[key]),
      areaStyle: { opacity: i ? 0.04 : 0.16 }, lineStyle: { type: i ? 'dashed' : 'solid' },
    })) }],
  }, true)
}
onMounted(() => {
  chart = init(root.value, null, { renderer: 'svg' })
  observer = new ResizeObserver(() => chart.resize())
  observer.observe(root.value)
  render()
})
watch(() => [props.scores, props.previous], render)
onBeforeUnmount(() => { observer?.disconnect(); chart?.dispose() })
</script>
<template>
  <figure class="radar">
    <div ref="root" style="height:222px" aria-hidden="true"></div>
    <figcaption>实线为本次<span v-if="previous"> · 虚线为同岗位上次</span></figcaption>
  </figure>
</template>
