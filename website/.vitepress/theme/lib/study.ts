/** Danh mục và lịch học (đọc từ Markdown lúc build), cùng các phép tính cần cả tiến độ. */
import { withBase } from 'vitepress'
import type { Card, Lesson, Stage, Topic, Week } from '../../content.ts'
import { data } from './study.data.ts'
import { newCardsLeft, progress, statusOf } from './progress.ts'
import { addDays, buildQueue, type Day } from './schedule.ts'

export type { Card, Lesson, Stage, Topic, Week }
export const { topics, lessons, stages, weeks } = data as unknown as { topics: Topic[]; lessons: Lesson[]; stages: Stage[]; weeks: Week[] }

const lessonById = new Map(lessons.map((lesson) => [lesson.id, lesson]))
export const lessonOf = (id: string): Lesson => lessonById.get(id)!

const [firstDay, firstMonth, firstYear] = weeks[0].startsOn.split('/')
export const plannedStart: Day = `${firstYear}-${firstMonth}-${firstDay}`
export const startDate = (): Day => progress.startDate || plannedStart
export const weekStart = (week: Week): Day => addDays(startDate(), (week.number - 1) * 7)

const plannedIds = new Set(weeks.flatMap((week) => [...week.deep, ...week.light, ...week.incidents]))
/** Bài không có trong lịch: chỉ học khi công việc cần. */
export const isOptional = (id: string): boolean => !plannedIds.has(id)

/** Bài đọc nhanh chỉ cần đọc qua (đang học); bài học kỹ, sự cố và việc thực hành phải xong. */
export function weekProgress(week: Week): { finished: number; total: number } {
  const checks = [
    ...[...week.deep, ...week.incidents].map((id) => statusOf(id) === 'done'),
    ...week.light.map((id) => statusOf(id) !== 'todo'),
    ...(week.task ? [Boolean(progress.tasks[week.number])] : []),
  ]
  return { finished: checks.filter(Boolean).length, total: checks.length }
}

export const isWeekFinished = (week: Week): boolean => {
  const { finished, total } = weekProgress(week)
  return finished === total
}

export function topicProgress(topicId: string): { done: number; learning: number; total: number } {
  const all = lessons.filter((lesson) => lesson.topic === topicId)
  return {
    done: all.filter((lesson) => statusOf(lesson.id) === 'done').length,
    learning: all.filter((lesson) => statusOf(lesson.id) === 'learning').length,
    total: all.length,
  }
}

/** Thẻ của bài mở khi bắt đầu học bài đó; thẻ tổng hợp mở khi xong các bài trong lịch của chủ đề. */
export function isUnlocked(card: Card): boolean {
  if (card.lessonId) return statusOf(card.lessonId) !== 'todo'
  const required = lessons.filter((lesson) => lesson.topic === card.topic && !isOptional(lesson.id))
  return required.length > 0 && required.every((lesson) => statusOf(lesson.id) === 'done')
}

export function cardsToday(cards: Card[], today: Day): Card[] {
  return buildQueue(cards.filter(isUnlocked), progress.reviews, today, newCardsLeft(today))
}

let cardsRequest: Promise<Card[]> | undefined
export function fetchCards(): Promise<Card[]> {
  cardsRequest ??= fetch(withBase('/cards.json')).then((response) => {
    if (!response.ok) throw new Error(`HTTP ${response.status}`)
    return response.json()
  }).catch((error) => { cardsRequest = undefined; throw error })
  return cardsRequest!
}
