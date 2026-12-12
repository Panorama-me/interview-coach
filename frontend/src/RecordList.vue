<script setup>
import Icon from './Icon.vue'
import { formatDate, statusNames } from './interview'

const props = defineProps({ entries: Array, roles: Array })
const roleName = id => props.roles.find(role => role.id === id)?.name || id
</script>

<template>
  <div class="record-list">
    <a v-for="entry in entries" :key="entry.id" class="record-row" :href="'#session/' + entry.id">
      <div class="record-name">
        <span class="record-icon" :class="entry.role"><Icon :name="entry.role === 'java' ? 'code' : 'layers'" :size="18" /></span>
        <span><strong>{{ roleName(entry.role) }}</strong><small>{{ entry.mode || '常规' }} · {{ formatDate(entry.createdAt) }}</small></span>
      </div>
      <div class="record-result">
        <span v-if="entry.score != null"><strong>{{ entry.score }}</strong> 分</span>
        <span v-else class="text-muted">{{ statusNames[entry.status] }}</span>
        <Icon name="arrow" :size="17" />
      </div>
    </a>
  </div>
</template>
