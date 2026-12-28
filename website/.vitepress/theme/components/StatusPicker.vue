<script setup lang="ts">
import { setStatus, statusOf, type Status } from '../lib/progress.ts'

defineProps<{ lessonId: string }>()
const options: { value: Status; label: string }[] = [
  { value: 'todo', label: 'Chưa học' }, { value: 'learning', label: 'Đang học' }, { value: 'done', label: 'Đã xong' },
]
</script>

<template>
  <div class="status-picker" role="group" :aria-label="`Trạng thái ${lessonId}`">
    <button
      v-for="option in options" :key="option.value" type="button" :class="option.value"
      :aria-pressed="statusOf(lessonId) === option.value" @click="setStatus(lessonId, option.value)"
    >{{ option.label }}</button>
  </div>
</template>
