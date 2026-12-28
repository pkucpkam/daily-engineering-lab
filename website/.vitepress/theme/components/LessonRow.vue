<script setup lang="ts">
import { withBase } from 'vitepress'
import { lessonOf } from '../lib/study.ts'
import StatusPicker from './StatusPicker.vue'

const props = defineProps<{ lessonId: string }>()
const lesson = lessonOf(props.lessonId)
</script>

<template>
  <li class="lesson-row">
    <a :href="withBase(lesson.url)"><span class="lesson-id" :data-lesson="lesson.id">{{ lesson.id }}</span> {{ lesson.title }}</a>
    <StatusPicker :lesson-id="lesson.id" />
  </li>
</template>
