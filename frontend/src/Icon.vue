<script setup>
defineProps({ name: String, size: { type: Number, default: 20 } })
const paths = {
  help: 'M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0M9 9a3 3 0 1 1 5 2.25Q12 12.6 12 14m0 3v.1',
  dice: 'M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zm2 4h.5v.5H7zm10 0h.5v.5H17zm-5 5h.5v.5H12zm-5 5h.5v.5H7zm10 0h.5v.5H17z',
  user: 'M16.5 8a4.5 4.5 0 1 1-9 0 4.5 4.5 0 0 1 9 0M4 21a8 6 0 1 1 16 0',
  calendar: 'M5 5h14q2 0 2 2v12q0 2-2 2H5q-2 0-2-2V7q0-2 2-2ZM3 10h18M8 3v4m8-4v4m-8 7h2m4 0h2m-8 3h2',
  file: 'M5 4q0-2 2-2h7l5 5v13q0 2-2 2H7q-2 0-2-2zM14 2v6h5M9 12h6m-6 4h4',
  check: 'M4 12l5 5L20 6',
  target: 'M21 12a9 9 0 1 1-9-9m4 9a4 4 0 1 1-4-4m0 4 5-5m0 0V4l4-2-1 3 2 1-3 2z',
  tune: 'M4 6h4m4 0h8M4 18h9m4 0h3M4 12h10m4 0h2M12 6a2 2 0 1 1-4 0 2 2 0 0 1 4 0m6 6a2 2 0 1 1-4 0 2 2 0 0 1 4 0m-1 6a2 2 0 1 1-4 0 2 2 0 0 1 4 0',
  bolt: 'M14 2L4 14h7l-1 8 10-13h-7z',
  history: 'M3 11a9 9 0 1 1 2 7M3 5v6h6m3-4v5l3 2',
  grid: 'M4 4h6v6H4zm10 0h6v6h-6zM4 14h6v6H4zm10 0h6v6h-6z',
  close: 'M6 6l12 12M6 18L18 6',
  down: 'M12 3v12m-5-5 5 5 5-5M4 15v5h16v-5',
  right: 'm9 6 6 6-6 6',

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
