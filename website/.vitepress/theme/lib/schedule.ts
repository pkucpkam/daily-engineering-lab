/** Luật tính ngày: tuần học hiện tại và lịch ôn thẻ. Hàm thuần, không đụng tới trình duyệt. */

/** Ngày dạng YYYY-MM-DD theo giờ địa phương. Dùng chuỗi để so sánh được và không lệch múi giờ. */
export type Day = string

export function toDay(date: Date): Day {
  const pad = (value: number) => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

export function addDays(day: Day, count: number): Day {
  const [year, month, date] = day.split('-').map(Number)
  return toDay(new Date(year, month - 1, date + count))
}

export function daysBetween(from: Day, to: Day): number {
  return Math.round((Date.parse(to) - Date.parse(from)) / 86_400_000)
}

export function formatDay(day: Day): string {
  return day.split('-').reverse().join('/')
}

/** Tuần theo lịch, bắt đầu từ 1. Trước ngày bắt đầu thì là tuần 1; sau tuần cuối thì đứng ở tuần cuối. */
export function weekOn(today: Day, startDate: Day, totalWeeks: number): number {
  const week = Math.floor(daysBetween(startDate, today) / 7) + 1
  return Math.min(Math.max(week, 1), totalWeeks)
}

export type Grade = 'forgot' | 'hard' | 'good'

export interface Review {
  /** Khoảng cách tới lần ôn kế tiếp, tính bằng ngày. 0 nghĩa là chưa thuộc, còn ôn lại trong hôm nay. */
  interval: number
  due: Day
  /** Số lần quên liên tiếp. Từ 3 lần trở lên thì nên đọc lại bài thay vì cố nhớ thẻ. */
  misses: number
}

const longestInterval = 180

export function nextReview(previous: Review | undefined, grade: Grade, today: Day): Review {
  const current = previous?.interval ?? 0
  if (grade === 'forgot') return { interval: 0, due: today, misses: (previous?.misses ?? 0) + 1 }
  const grown = grade === 'hard'
    ? Math.max(1, Math.round(current * 1.2))
    : current === 0 ? 1 : current < 3 ? 3 : Math.round(current * 2.3)
  const interval = Math.min(grown, longestInterval)
  return { interval, due: addDays(today, interval), misses: 0 }
}

/** Thẻ đến hạn trước (quá hạn lâu nhất lên đầu), sau đó là thẻ mới, có giới hạn để không bị ngợp. */
export function buildQueue<T extends { id: string }>(cards: T[], reviews: Record<string, Review>, today: Day, newLimit: number): T[] {
  const due = cards.filter((card) => reviews[card.id] && reviews[card.id].due <= today)
    .sort((a, b) => reviews[a.id].due.localeCompare(reviews[b.id].due))
  const fresh = cards.filter((card) => !reviews[card.id]).slice(0, Math.max(0, newLimit))
  return [...due, ...fresh]
}
