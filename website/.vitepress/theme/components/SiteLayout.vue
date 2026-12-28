<script setup lang="ts">
import { useData } from 'vitepress'
import DefaultTheme from 'vitepress/theme-without-fonts'
import { computed, onMounted, ref, watch } from 'vue'
import { isReady, loadProgress, progress, saveFailed } from '../lib/progress.ts'
import LessonHeader from './LessonHeader.vue'

const { frontmatter, page } = useData()
const revealed = ref(false)
const isLocked = computed(() => Boolean(frontmatter.value.spoiler) && !revealed.value)
const isHint = computed(() => page.value.filePath.endsWith('hints.md'))

watch(() => page.value.filePath, () => { revealed.value = false })
onMounted(loadProgress)

/** Đánh dấu bài đã học ngay trên menu bên trái mà không phải thay menu của VitePress. */
const sidebarMarks = computed(() => {
  const select = (status: string) => Object.entries(progress.lessons).filter(([, value]) => value === status).map(([id]) => `.lesson-id[data-lesson="${id}"]`).join(',')
  const done = select('done')
  const learning = select('learning')
  return (done && `${done}{background:var(--vp-c-brand-3);color:#fff}`) + (learning && `${learning}{box-shadow:inset 0 0 0 1.5px var(--vp-c-brand-2);color:var(--vp-c-brand-1)}`)
})
</script>

<template>
  <component :is="'style'" v-if="isReady">{{ sidebarMarks }}</component>
  <DefaultTheme.Layout :class="{ 'is-locked': isLocked }">
    <template #doc-before>
      <p v-if="saveFailed" class="lab-notice" role="alert">Trình duyệt không cho lưu dữ liệu, nên tiến độ sẽ mất khi đóng trang. Hãy tắt chế độ ẩn danh hoặc cho phép lưu trữ.</p>
      <LessonHeader v-if="frontmatter.lesson" :lesson="frontmatter.lesson" />
      <section v-if="isLocked" class="spoiler-gate">
        <h2>{{ isHint ? 'Bạn đã tự điều tra chưa?' : 'Bạn đã tự làm chưa?' }}</h2>
        <p v-if="isHint">Viết ra ít nhất hai giả thuyết và cách kiểm tra từng cái, rồi hãy mở. Trong trang, gợi ý vẫn được giấu theo từng mức.</p>
        <p v-else>Xem đáp án trước khi thử thì gần như không nhớ được gì. Bí thật sau khoảng 30 phút thì cứ mở.</p>
        <button class="lab-button primary" type="button" @click="revealed = true">{{ isHint ? 'Mở gợi ý' : 'Mở đáp án' }}</button>
      </section>
    </template>
  </DefaultTheme.Layout>
</template>
