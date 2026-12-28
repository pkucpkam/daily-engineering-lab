<script setup lang="ts">
import { withBase } from 'vitepress'
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { newCardsPerDay, progress, reviewCard } from '../lib/progress.ts'
import { nextReview, toDay, type Grade } from '../lib/schedule.ts'
import { cardsToday, fetchCards, isUnlocked, lessonOf, topics, type Card } from '../lib/study.ts'

const cards = ref<Card[]>([])
const queue = ref<Card[]>([])
const state = ref<'loading' | 'failed' | 'ready'>('loading')
const isFlipped = ref(false)
const reviewed = ref(0)
const answer = ref<HTMLElement>()

const card = computed(() => queue.value[0])
const lesson = computed(() => card.value?.lessonId ? lessonOf(card.value.lessonId) : undefined)
const topicTitle = computed(() => topics.find((topic) => topic.id === card.value?.topic)?.title)
const unlockedCount = computed(() => cards.value.filter(isUnlocked).length)
const needsReread = computed(() => (progress.reviews[card.value?.id]?.misses ?? 0) >= 3)

const grades: { grade: Grade; label: string; key: string }[] = [
  { grade: 'forgot', label: 'Quên', key: '1' }, { grade: 'hard', label: 'Nhớ lơ mơ', key: '2' }, { grade: 'good', label: 'Nhớ rõ', key: '3' },
]
function dueLabel(grade: Grade): string {
  const { interval } = nextReview(progress.reviews[card.value.id], grade, toDay(new Date()))
  return interval === 0 ? 'lát nữa' : `${interval} ngày`
}

async function load() {
  state.value = 'loading'
  try {
    cards.value = await fetchCards()
    queue.value = cardsToday(cards.value, toDay(new Date()))
    state.value = 'ready'
  } catch { state.value = 'failed' }
}

async function flip() {
  isFlipped.value = true
  await nextTick()
  answer.value?.focus({ preventScroll: true })
}

function rate(grade: Grade) {
  const [current, ...rest] = queue.value
  reviewCard(current.id, grade)
  queue.value = grade === 'forgot' ? [...rest, current] : rest
  if (grade !== 'forgot') reviewed.value++
  isFlipped.value = false
}

function onKey(event: KeyboardEvent) {
  if (!card.value || event.ctrlKey || event.metaKey || event.altKey || event.repeat) return
  if ((event.target as HTMLElement).closest('a, button, input, textarea, [contenteditable], [role="dialog"]')) return
  if (!isFlipped.value && (event.key === ' ' || event.key === 'Enter')) { event.preventDefault(); flip() }
  const chosen = grades.find(({ key }) => key === event.key)
  if (isFlipped.value && chosen) rate(chosen.grade)
}

onMounted(() => { load(); window.addEventListener('keydown', onKey) })
onBeforeUnmount(() => window.removeEventListener('keydown', onKey))
</script>

<template>
  <main class="page narrow">
    <h1>Ôn thẻ</h1>
    <p v-if="state === 'loading'" class="muted">Đang tải thẻ…</p>
    <p v-else-if="state === 'failed'" class="lab-notice" role="alert">Không tải được bộ thẻ. Kiểm tra kết nối rồi <button class="lab-link" type="button" @click="load">thử lại</button>.</p>

    <template v-else-if="card">
      <p class="muted">Còn {{ queue.length }} thẻ. Nói câu trả lời thành tiếng trước khi lật.</p>
      <article class="flashcard">
        <p class="flashcard-source">
          <template v-if="lesson"><strong>{{ lesson.id }}</strong> · {{ lesson.title }}</template>
          <template v-else><strong>Tổng hợp</strong> · {{ topicTitle }}</template>
        </p>
        <div class="flashcard-text question" v-html="card.front" />
        <div v-if="isFlipped" ref="answer" class="flashcard-text answer" tabindex="-1" v-html="card.back" />
        <p v-if="isFlipped && needsReread && lesson" class="lab-notice">Bạn đã quên thẻ này nhiều lần. <a :href="withBase(lesson.url)">Đọc lại bài {{ lesson.id }}</a> sẽ nhanh hơn học thuộc.</p>
      </article>
      <button v-if="!isFlipped" class="lab-button primary wide" type="button" @click="flip">Xem đáp án</button>
      <div v-else class="grades">
        <button v-for="item in grades" :key="item.grade" class="lab-button" type="button" @click="rate(item.grade)">
          {{ item.label }}<small>{{ dueLabel(item.grade) }}</small>
        </button>
      </div>
      <p class="muted keys">Phím tắt: Space để lật, 1, 2, 3 để chấm.</p>
    </template>

    <template v-else>
      <p v-if="reviewed">Xong {{ reviewed }} thẻ cho hôm nay. Mai quay lại.</p>
      <p v-else-if="unlockedCount">Hôm nay không còn thẻ nào. Mỗi ngày mở tối đa {{ newCardsPerDay }} thẻ mới để không bị dồn.</p>
      <template v-else>
        <p>Bộ này có {{ cards.length }} thẻ, nhưng chỉ mở thẻ của bài bạn đã bắt đầu học. Đánh dấu một bài là "Đang học" thì thẻ của bài đó sẽ hiện ở đây.</p>
        <a class="lab-button primary" :href="withBase('/')">Xem bài tuần này</a>
      </template>
    </template>
  </main>
</template>
