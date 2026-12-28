<script setup lang="ts">
import { withBase } from 'vitepress'
import { computed, ref } from 'vue'
import { emptyProgress, parseProgress, progress, replaceProgress, setStartDate } from '../lib/progress.ts'
import { addDays, formatDay, toDay } from '../lib/schedule.ts'
import { lessons, startDate, topicProgress, topics, weeks } from '../lib/study.ts'

const axes = [...new Set(topics.map((topic) => topic.axis))]
const doneCount = computed(() => lessons.filter((lesson) => progress.lessons[lesson.id] === 'done').length)
const learningCount = computed(() => Object.values(progress.lessons).filter((status) => status === 'learning').length)
const endDate = computed(() => addDays(startDate(), weeks.length * 7 - 1))
const message = ref('')
const isError = ref(false)

function say(text: string, error = false) {
  message.value = text
  isError.value = error
}

function exportFile() {
  const url = URL.createObjectURL(new Blob([JSON.stringify(progress, null, 2)], { type: 'application/json' }))
  Object.assign(document.createElement('a'), { href: url, download: `tien-do-${toDay(new Date())}.json` }).click()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

async function importFile(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  const imported = parseProgress(await file.text())
  input.value = ''
  if (!imported) return say('File này không phải file tiến độ đã xuất từ trang này. Dữ liệu hiện tại được giữ nguyên.', true)
  if (!window.confirm(`Thay toàn bộ tiến độ trên máy này bằng file "${file.name}"?`)) return
  replaceProgress(imported)
  say('Đã nhập tiến độ.')
}

function reset() {
  if (!window.confirm('Xóa toàn bộ tiến độ và lịch ôn thẻ trên trình duyệt này? Không khôi phục được nếu chưa xuất file.')) return
  replaceProgress(emptyProgress())
  say('Đã xóa tiến độ.')
}
</script>

<template>
  <main class="page">
    <h1>Tiến độ</h1>
    <p>Đã xong {{ doneCount }}/{{ lessons.length }} bài, đang học {{ learningCount }}.</p>

    <section v-for="axis in axes" :key="axis">
      <h2>{{ axis }}</h2>
      <ul class="topic-list">
        <li v-for="topic in topics.filter((item) => item.axis === axis)" :key="topic.id">
          <a :href="withBase(topic.url)">{{ topic.title }}</a>
          <span class="bar" aria-hidden="true">
            <span class="done" :style="{ width: `${topicProgress(topic.id).done / topicProgress(topic.id).total * 100}%` }" />
            <span class="learning" :style="{ width: `${topicProgress(topic.id).learning / topicProgress(topic.id).total * 100}%` }" />
          </span>
          <span class="count">{{ topicProgress(topic.id).done }}/{{ topicProgress(topic.id).total }}</span>
        </li>
      </ul>
    </section>

    <section id="lich">
      <h2>Lịch học</h2>
      <p>Trễ thì dời ngày bắt đầu để mọi tuần lùi theo.</p>
      <label class="field">Ngày bắt đầu tuần 1 <input type="date" :value="startDate()" @change="setStartDate(($event.target as HTMLInputElement).value)"></label>
      <p class="muted">Theo lịch này, bạn xong ngày {{ formatDay(endDate) }}.</p>
    </section>

    <section>
      <h2>Sao lưu</h2>
      <p>Tiến độ chỉ nằm trong trình duyệt này. Xóa dữ liệu duyệt web là mất, nên thỉnh thoảng hãy xuất file. Sang máy khác thì nhập file đó vào.</p>
      <div class="actions">
        <button class="lab-button primary" type="button" @click="exportFile">Xuất file</button>
        <label class="lab-button file">Nhập file<input type="file" accept="application/json,.json" @change="importFile"></label>
        <button class="lab-button danger" type="button" @click="reset">Xóa tiến độ</button>
      </div>
      <p v-if="message" :class="{ 'lab-notice': isError }" role="status">{{ message }}</p>
    </section>
  </main>
</template>
