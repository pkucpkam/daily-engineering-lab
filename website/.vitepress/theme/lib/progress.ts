/** Tiến độ học, lưu trong localStorage của trình duyệt này. Không gửi đi đâu. */
import { reactive, ref } from 'vue'
import { nextReview, toDay, type Day, type Grade, type Review } from './schedule.ts'

export type Status = 'todo' | 'learning' | 'done'

export interface Progress {
  startDate: Day
  lessons: Record<string, Exclude<Status, 'todo'>>
  /** Việc thực hành của từng tuần, theo số tuần. */
  tasks: Record<string, true>
  reviews: Record<string, Review>
  /** Số thẻ mới đã mở trong ngày, để giữ giới hạn thẻ mới. */
  newCards: { day: Day; count: number }
}

const storageKey = 'daily-engineering-lab:progress'
export const newCardsPerDay = 15

export function emptyProgress(): Progress {
  return { startDate: '', lessons: {}, tasks: {}, reviews: {}, newCards: { day: '', count: 0 } }
}

const isDay = (value: unknown): value is Day => typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value)
const isRecord = (value: unknown): value is Record<string, any> => typeof value === 'object' && value !== null && !Array.isArray(value)

/** File nhập vào có thể hỏng hoặc bị sửa tay: chỉ giữ phần đúng dạng, trả null nếu không phải file tiến độ. */
export function parseProgress(text: string): Progress | null {
  let raw: unknown
  try { raw = JSON.parse(text) } catch { return null }
  if (!isRecord(raw) || !isRecord(raw.lessons) || !isRecord(raw.reviews)) return null
  const pick = (source: unknown, valid: (value: any) => boolean) =>
    Object.fromEntries(Object.entries(isRecord(source) ? source : {}).filter(([key, value]) => /^[\w-]+$/.test(key) && valid(value)))
  return {
    startDate: isDay(raw.startDate) ? raw.startDate : '',
    lessons: pick(raw.lessons, (value) => value === 'learning' || value === 'done'),
    tasks: pick(raw.tasks, (value) => value === true),
    reviews: pick(raw.reviews, (value) => isRecord(value) && Number.isFinite(value.interval) && isDay(value.due) && Number.isFinite(value.misses)),
    newCards: isRecord(raw.newCards) && isDay(raw.newCards.day) && Number.isFinite(raw.newCards.count) ? { day: raw.newCards.day, count: raw.newCards.count } : { day: '', count: 0 },
  }
}

export const progress = reactive<Progress>(emptyProgress())
/** false khi dựng trang tĩnh và trước khi đọc xong localStorage. */
export const isReady = ref(false)
export const saveFailed = ref(false)

export function loadProgress(): void {
  const read = () => {
    try { Object.assign(progress, parseProgress(localStorage.getItem(storageKey) ?? '') ?? emptyProgress()) } catch { saveFailed.value = true }
  }
  read()
  isReady.value = true
  // Mở nhiều tab: tab khác ghi thì tab này đọc lại, để không ghi đè bằng dữ liệu cũ.
  window.addEventListener('storage', (event) => { if (event.key === storageKey || event.key === null) read() })
}

function save(): void {
  try {
    localStorage.setItem(storageKey, JSON.stringify(progress))
    saveFailed.value = false
  } catch { saveFailed.value = true }
}

export function statusOf(lessonId: string): Status {
  return progress.lessons[lessonId] ?? 'todo'
}

export function setStatus(lessonId: string, status: Status): void {
  if (status === 'todo') delete progress.lessons[lessonId]
  else progress.lessons[lessonId] = status
  save()
}

export function toggleTask(week: number): void {
  if (progress.tasks[week]) delete progress.tasks[week]
  else progress.tasks[week] = true
  save()
}

export function setStartDate(day: Day): void {
  if (!isDay(day)) return
  progress.startDate = day
  save()
}

export function newCardsLeft(today: Day): number {
  return newCardsPerDay - (progress.newCards.day === today ? progress.newCards.count : 0)
}

export function reviewCard(cardId: string, grade: Grade): Review {
  const today = toDay(new Date())
  const previous = progress.reviews[cardId]
  if (!previous) progress.newCards = { day: today, count: newCardsPerDay - newCardsLeft(today) + 1 }
  progress.reviews[cardId] = nextReview(previous, grade, today)
  save()
  return progress.reviews[cardId]
}

export function replaceProgress(next: Progress): void {
  Object.assign(progress, next)
  save()
}
