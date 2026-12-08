<script setup>
defineProps({ name: String, size: { type: Number, default: 20 } })
const paths = {
  conversation: 'M5 5h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H9l-4 4v-4a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM7 10h10m-10 3h6',
  home: 'M3 10l9-7 9 7v10H3z M9 20v-6h6v6',
  trend: 'M3 18h18M5 15l5-5 4 2 6-7m-5 0h5v5',
  book: 'M12 6c-3-2-6-2-9-1v14c3-1 6-1 9 1 3-2 6-2 9-1V5c-3-1-6-1-9 1v14',
  code: 'm8 6-6 6 6 6m8-12 6 6-6 6m-3-15-2 18',
  layers: 'm12 3 10 5-10 5L2 8zm10 9-10 5-10-5m20 4-10 5-10-5',
  arrow: 'M3 12h17m-6-6 6 6-6 6',
  back: 'M21 12H4m6-6-6 6 6 6',
  chevron: 'm6 9 6 6 6-6',
  external: 'M13 5h6v6m0-6-8 8m6 0v6H5V7h6',
  clock: 'M12 7v5l3 2m7-2a10 10 0 1 1-20 0 10 10 0 0 1 20 0',
  mic: 'M9 5a3 3 0 0 1 6 0v7a3 3 0 0 1-6 0zM5 11v1a7 7 0 0 0 14 0v-1m-7 8v3m-4 0h8',
  volume: 'M3 9h4l5-4v14l-5-4H3zm13 0a4 4 0 0 1 0 6m3-9a8 8 0 0 1 0 12',
  info: 'M12 11v6m0-10v.1m10 4.9a10 10 0 1 1-20 0 10 10 0 0 1 20 0',
  refresh: 'M20 7v5h-5M4 17v-5h5m11 0a8 8 0 0 0-13-6m-3 6a8 8 0 0 0 13 6',
  stop: 'M6 6h12v12H6z',
  search: 'M15 15l5 5m-3-10a7 7 0 1 1-14 0 7 7 0 0 1 14 0',
  exit: 'M10 4H4v16h6m0-8h11m-4-4 4 4-4 4',
}
</script>

<template>
  <svg :width="size" :height="size" viewBox="0 0 24 24" fill="none" stroke="currentColor"
       stroke-width="1.65" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
    <path :d="paths[name]" />
  </svg>
</template>
