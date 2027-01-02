import assert from 'node:assert/strict'
import fs from 'node:fs'
import path from 'node:path'
import { test } from 'node:test'
import { isExcluded, isSpoiler, loadCards, loadCurriculum, loadPlan, pagePath, resolveLink } from '../.vitepress/content.ts'
import { githubSlug, looksLikeMath, renderMathInHtml } from '../.vitepress/markdown.ts'
import { emptyProgress, parseProgress } from '../.vitepress/theme/lib/progress.ts'
import { addDays, buildQueue, nextReview, weekOn } from '../.vitepress/theme/lib/schedule.ts'

const { topics, lessons } = loadCurriculum()
const { stages, weeks } = loadPlan()

test('lịch học đủ tuần liên tiếp và chỉ dùng mã bài có trong danh mục', () => {
  const ids = new Set(lessons.map((lesson) => lesson.id))
  assert.equal(ids.size, lessons.length)
  assert.ok(lessons.length > 200 && topics.length > 20)
  weeks.forEach((week, index) => {
    assert.equal(week.number, index + 1)
    assert.ok(week.buffer ? week.task : week.deep.length + week.light.length + week.incidents.length > 0 || week.task, `tuần ${week.number} trống`)
    for (const id of [...week.deep, ...week.light, ...week.incidents]) assert.ok(ids.has(id), id)
  })
  for (const stage of stages) assert.ok(stage.goal && stage.exit, stage.title)
})

test('mọi thẻ đều gắn được với bài hoặc chủ đề', () => {
  const ids = new Set(lessons.map((lesson) => lesson.id))
  const topicIds = new Set(topics.map((topic) => topic.id))
  for (const card of loadCards(renderMathInHtml)) {
    assert.ok(topicIds.has(card.topic), card.id)
    if (card.lessonId) assert.ok(ids.has(card.lessonId), card.id)
    assert.ok(card.front && card.back, card.id)
  }
})

test('không đưa lên web ghi chú riêng và BRIEF; đáp án bị khóa', () => {
  assert.ok(isExcluded('01-software-engineering/database/01-x/my-notes.md'))
  assert.ok(isExcluded('weekly-log/2027-01.md'))
  assert.ok(isExcluded('03-production-troubleshooting/incident-labs/01-x/BRIEF.md'))
  assert.ok(!isExcluded('ROADMAP.md'))
  assert.ok(isSpoiler('a/solutions.md') && isSpoiler('a/solution.md') && isSpoiler('a/hints.md') && !isSpoiler('a/exercises.md'))
})

test('trang khóa học có danh sách và bài đã dựng', () => {
  const publicRoot = path.resolve(import.meta.dirname, '..', '..', 'public', 'khoa-hoc')
  const library = JSON.parse(fs.readFileSync(path.join(publicRoot, 'library.json'), 'utf8'))
  const lessonCount = library.courses.reduce((count: number, course: any) =>
    count + course.topics.reduce((topicCount: number, topic: any) => topicCount + topic.lessons.length, 0), 0)
  assert.ok(library.courses.length >= 59)
  assert.ok(lessonCount >= 2800)
  assert.ok(fs.existsSync(path.join(publicRoot, 'index.html')))
  assert.ok(fs.existsSync(path.join(publicRoot, 'app.js')))
  assert.ok(fs.existsSync(path.join(publicRoot, 'lessons')))
})

test('đổi đường dẫn và link', () => {
  assert.equal(pagePath('README.md'), 'gioi-thieu.md')
  assert.equal(pagePath('a/Đường 30 (Khó).md'), 'a/duong-30-kho.md')
  const from = '01-software-engineering/database/README.md'
  assert.equal(resolveLink('./15-timeout-chain/README.md#x', from), '/01-software-engineering/database/15-timeout-chain/index.md#x')
  assert.equal(resolveLink('./15-timeout-chain/', from), '/01-software-engineering/database/15-timeout-chain/index.md')
  assert.match(resolveLink('../../weekly-log/README.md', from), /^https:\/\/github\.com/)
  assert.equal(resolveLink('https://example.com', from), 'https://example.com')
})

test('phân biệt công thức với tiền và mã lệnh', () => {
  for (const source of ['O(1)', 'n', 'C_a', '\\ge 100', 'O(\\text{chiều sâu})']) assert.ok(looksLikeMath(source), source)
  for (const source of ['15/tháng thêm một giờ là khoảng ', '2, ra ', 'SpringCGLIB', '9.000** | 200 + 2.000 = **']) assert.ok(!looksLikeMath(source), source)
  assert.equal(githubSlug('4. Lịch từng tuần'), '4-lịch-từng-tuần')
})

test('tính tuần và lịch ôn thẻ', () => {
  assert.equal(weekOn('2026-12-28', '2027-01-04', 109), 1)
  assert.equal(weekOn('2027-01-10', '2027-01-04', 109), 1)
  assert.equal(weekOn('2027-01-11', '2027-01-04', 109), 2)
  assert.equal(weekOn('2035-01-01', '2027-01-04', 109), 109)
  assert.equal(addDays('2027-12-31', 1), '2028-01-01')

  const today = '2027-01-04'
  const intervals: number[] = []
  let review = nextReview(undefined, 'good', today)
  for (let step = 0; step < 9; step++) { intervals.push(review.interval); review = nextReview(review, 'good', review.due) }
  assert.deepEqual(intervals, [1, 3, 7, 16, 37, 85, 180, 180, 180])
  const forgotten = nextReview(review, 'forgot', today)
  assert.deepEqual(forgotten, { interval: 0, due: today, misses: 1 })
  assert.equal(nextReview(forgotten, 'forgot', today).misses, 2)

  const cards = ['new1', 'new2', 'late', 'due', 'later'].map((id) => ({ id }))
  const at = (due: string) => ({ interval: 1, due, misses: 0 })
  const queue = buildQueue(cards, { late: at('2027-01-01'), due: at(today), later: at('2027-02-01') }, today, 1)
  assert.deepEqual(queue.map((card) => card.id), ['late', 'due', 'new1'])
})

test('file tiến độ: xuất rồi nhập giữ nguyên, file lạ bị từ chối', () => {
  const saved = { ...emptyProgress(), startDate: '2027-01-04', lessons: { 'DB-01': 'done' as const }, tasks: { 3: true as const }, reviews: { 'DB-01-1': { interval: 3, due: '2027-01-07', misses: 0 } } }
  assert.deepEqual(parseProgress(JSON.stringify(saved)), saved)
  assert.equal(parseProgress('không phải json'), null)
  assert.equal(parseProgress('{"a":1}'), null)
  assert.deepEqual(parseProgress('{"lessons":{"DB-01":"hack","x{}":"done"},"reviews":{"a":null}}')!.lessons, {})
})
