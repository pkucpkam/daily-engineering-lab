<script setup lang="ts">
import { useData, withBase } from 'vitepress'
import { computed } from 'vue'
import { pageUrlOf } from '../lib/url.ts'
import { lessonOf } from '../lib/study.ts'
import StatusPicker from './StatusPicker.vue'

interface Tab { label: string; url: string; spoiler: boolean }
const props = defineProps<{ lesson: { id: string; topic: string; tabs: Tab[] } }>()
const { page } = useData()
const current = computed(() => pageUrlOf(page.value.relativePath))
const phase = computed(() => lessonOf(props.lesson.id).phase)
</script>

<template>
  <header class="lesson-header">
    <div class="lesson-meta">
      <span><strong>{{ lesson.id }}</strong> · {{ phase }}</span>
      <StatusPicker :lesson-id="lesson.id" />
    </div>
    <nav v-if="lesson.tabs.length > 1" class="lesson-tabs" aria-label="Các phần của bài">
      <a v-for="tab in lesson.tabs" :key="tab.url" :href="withBase(tab.url)" :aria-current="tab.url === current ? 'page' : undefined">{{ tab.label }}</a>
    </nav>
  </header>
</template>
