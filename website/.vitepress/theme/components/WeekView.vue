<script setup lang="ts">
import { withBase } from 'vitepress'
import { computed, onMounted, ref } from 'vue'
import { isReady, progress, toggleTask } from '../lib/progress.ts'
import { addDays, daysBetween, formatDay, toDay, weekOn } from '../lib/schedule.ts'
import { cardsToday, fetchCards, isWeekFinished, stages, startDate, weekProgress, weeks, weekStart, type Card } from '../lib/study.ts'
import LessonRow from './LessonRow.vue'

const today = ref('')
const picked = ref<number>()
const cards = ref<Card[]>([])
onMounted(() => {
  today.value = toDay(new Date())
  fetchCards().then((loaded) => { cards.value = loaded }).catch(() => {})
})

const currentNumber = computed(() => today.value ? weekOn(today.value, startDate(), weeks.length) : 1)
const week = computed(() => weeks[(picked.value ?? currentNumber.value) - 1])
const stage = computed(() => stages[week.value.stage])
const isCurrent = computed(() => week.value.number === currentNumber.value)
const daysUntilStart = computed(() => today.value ? daysBetween(today.value, startDate()) : 0)
const counts = computed(() => weekProgress(week.value))
const dueCount = computed(() => today.value ? cardsToday(cards.value, today.value).length : 0)
const firstUnfinished = computed(() => weeks.find((item) => !isWeekFinished(item)))
const isBehind = computed(() => isCurrent.value && (firstUnfinished.value?.number ?? Infinity) < currentNumber.value)
const heading = computed(() => !isCurrent.value ? `Tuần ${week.value.number}` : daysUntilStart.value > 0 ? 'Tuần đầu tiên' : 'Tuần này')

function go(number: number) {
  picked.value = Math.min(Math.max(number, 1), weeks.length)
}
</script>

<template>
  <main class="page">
    <header class="week-header">
      <div>
        <h1>{{ heading }}</h1>
        <p class="muted">
          {{ stage.title }}<br>
          Tuần {{ week.number }}/{{ weeks.length }}, {{ formatDay(weekStart(week)) }} – {{ formatDay(addDays(weekStart(week), 6)) }}<template v-if="week.hours">, khoảng {{ String(week.hours).replace('.', ',') }} giờ</template>
        </p>
      </div>
      <div class="week-nav">
        <button class="lab-button" type="button" :disabled="week.number === 1" @click="go(week.number - 1)">Tuần trước</button>
        <button v-if="!isCurrent" class="lab-button" type="button" @click="picked = undefined">Tuần này</button>
        <button class="lab-button" type="button" :disabled="week.number === weeks.length" @click="go(week.number + 1)">Tuần sau</button>
      </div>
    </header>

    <div class="timeline" role="group" aria-label="Chọn tuần">
      <button
        v-for="item in weeks" :key="item.number" type="button" :title="`Tuần ${item.number}`" :aria-label="`Tuần ${item.number}`"
        :class="{ finished: isReady && isWeekFinished(item), current: item.number === currentNumber, picked: item.number === week.number, 'stage-start': item.number > 1 && item.stage !== weeks[item.number - 2].stage }"
        @click="go(item.number)"
      />
    </div>

    <p v-if="isCurrent && daysUntilStart > 0" class="lab-notice">Lịch bắt đầu sau {{ daysUntilStart }} ngày. Muốn học ngay, <a :href="withBase('/tien-do#lich')">đổi ngày bắt đầu</a>, và xem <a :href="withBase('/STUDY-PLAN')">việc cần chuẩn bị trước tuần 1</a>.</p>
    <p v-else-if="isBehind" class="lab-notice">
      Tuần {{ firstUnfinished!.number }} chưa xong. <button class="lab-link" type="button" @click="go(firstUnfinished!.number)">Mở tuần đó</button>
      hoặc <a :href="withBase('/tien-do#lich')">dời lịch</a>. Đừng học dồn.
    </p>

    <div class="week-body">
      <div>
        <section v-if="week.deep.length">
          <h2>Học kỹ</h2>
          <ul class="lesson-list deep"><LessonRow v-for="id in week.deep" :key="id" :lesson-id="id" /></ul>
        </section>
        <section v-if="week.light.length">
          <h2>Đọc nhanh</h2>
          <p class="muted">Chỉ cần nắm ý chính, đánh dấu "Đang học" là đủ.</p>
          <ul class="lesson-list"><LessonRow v-for="id in week.light" :key="id" :lesson-id="id" /></ul>
        </section>
        <section v-if="week.incidents.length">
          <h2>Điều tra sự cố</h2>
          <ul class="lesson-list"><LessonRow v-for="id in week.incidents" :key="id" :lesson-id="id" /></ul>
        </section>
        <section v-if="week.task">
          <h2>{{ week.buffer ? 'Tuần đệm' : 'Thực hành' }}</h2>
          <label class="task"><input type="checkbox" :checked="Boolean(progress.tasks[week.number])" @change="toggleTask(week.number)"> <span>{{ week.task }}</span></label>
        </section>
      </div>

      <aside>
        <section>
          <h2>Ôn thẻ hôm nay</h2>
          <p v-if="dueCount">{{ dueCount }} thẻ đang chờ.</p>
          <p v-else class="muted">Không có thẻ nào. Thẻ của một bài mở ra khi bạn đánh dấu bài đó.</p>
          <a v-if="dueCount" class="lab-button primary" :href="withBase('/on-tap')">Ôn ngay</a>
        </section>
        <section>
          <h2>Đã xong tuần này</h2>
          <p>{{ counts.finished }}/{{ counts.total }} việc</p>
        </section>
        <section>
          <h2>Mục tiêu của chặng</h2>
          <p>{{ stage.goal }}</p>
          <p><strong>Qua chặng khi:</strong> {{ stage.exit.replaceAll('`', '') }}</p>
        </section>
      </aside>
    </div>
  </main>
</template>
