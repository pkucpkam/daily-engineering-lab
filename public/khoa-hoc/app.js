const statusLabels = { todo: 'Chưa học', learning: 'Đang học', done: 'Xong', skipped: 'Bỏ qua' }
const base = new URL('.', document.baseURI).pathname.replace(/\/$/, '')
const mainElement = document.querySelector('#main')
const searchInput = document.querySelector('#search')
const errorElement = document.querySelector('#error')
const storageKey = 'daily-engineering-lab:khoa-hoc'

let courses = []
let progress = { pinnedCourses: [], lessons: {} }
const lessonContexts = new Map()

const withoutMarks = (text) => text.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/g, 'd')
const statusOf = (lessonId) => progress.lessons[lessonId]?.status ?? 'todo'
const lessonsOf = (course) => course.topics.flatMap((topic) => topic.lessons)

function element(tagName, properties = {}, ...children) {
  const node = Object.assign(document.createElement(tagName), properties)
  node.append(...children.filter((child) => child !== null))
  return node
}

function showError(message) {
  errorElement.textContent = message
  errorElement.hidden = !message
}

function loadProgress() {
  try { progress = { pinnedCourses: [], lessons: {}, ...JSON.parse(localStorage.getItem(storageKey) ?? '{}') } }
  catch { progress = { pinnedCourses: [], lessons: {} } }
}

function saveProgress() {
  try { localStorage.setItem(storageKey, JSON.stringify(progress)); showError('') }
  catch { showError('Trình duyệt không lưu được tiến độ.') }
}

function setLessonStatus(lessonId, status) {
  if (status === 'todo') delete progress.lessons[lessonId]
  else progress.lessons[lessonId] = { status, note: progress.lessons[lessonId]?.note ?? '', updatedAt: new Date().toISOString() }
  saveProgress()
  renderPage()
}

function summarize(course) {
  const lessons = lessonsOf(course)
  const done = lessons.filter((lesson) => statusOf(lesson.id) === 'done').length
  const skipped = lessons.filter((lesson) => statusOf(lesson.id) === 'skipped').length
  const total = lessons.length - skipped
  const nextLesson = lessons.find((lesson) => statusOf(lesson.id) === 'learning') ?? lessons.find((lesson) => statusOf(lesson.id) === 'todo')
  return { done, total, nextLesson }
}

function progressBar({ done, total }) {
  return element('span', { className: 'progress' },
    element('progress', { max: total || 1, value: done, ariaLabel: 'Tiến độ' }), `${done}/${total}`)
}

function courseRow(course) {
  const summary = summarize(course)
  const pinned = progress.pinnedCourses.includes(course.id)
  const pin = element('button', { type: 'button', textContent: pinned ? 'Bỏ theo' : 'Theo khóa này' })
  pin.onclick = () => {
    progress.pinnedCourses = pinned ? progress.pinnedCourses.filter((id) => id !== course.id) : [...progress.pinnedCourses, course.id]
    saveProgress()
    renderPage()
  }
  return element('li', { className: 'row' },
    element('a', { href: `#/course/${course.id}`, textContent: course.title }), progressBar(summary), pin)
}

function lessonRow(lesson, detail = '') {
  const status = statusOf(lesson.id)
  const note = progress.lessons[lesson.id]?.note?.trim()
  return element('li', { className: 'row' },
    element('a', { href: `#/lesson/${lesson.id}`, textContent: lesson.title }),
    detail ? element('span', { className: 'muted', textContent: detail }) : null,
    note ? element('span', { className: 'muted', textContent: 'có ghi chú' }) : null,
    element('span', { className: `status ${status}`, textContent: statusLabels[status] }))
}

const section = (title, ...children) => element('section', {}, element('h2', { textContent: title }), ...children)
const list = (items) => element('ul', { className: 'rows' }, ...items)

function renderHome() {
  const pinned = courses.filter((course) => progress.pinnedCourses.includes(course.id))
  const learning = [...lessonContexts.values()].filter(({ lesson }) => statusOf(lesson.id) === 'learning')
  mainElement.replaceChildren(
    element('h1', { textContent: 'Khóa học' }),
    element('p', { className: 'muted', textContent: `${courses.length} khóa, ${lessonContexts.size} bài.` }),
    ...(learning.length ? [section('Đang học', list(learning.map(({ lesson, course }) => lessonRow(lesson, course.title))))] : []),
    section('Khóa đang theo', pinned.length ? list(pinned.map(courseRow)) : element('p', { className: 'muted', textContent: 'Chưa có khóa nào.' })),
    section('Các khóa', list(courses.filter((course) => !pinned.includes(course)).map(courseRow))),
  )
}

function renderCourse(course) {
  const summary = summarize(course)
  mainElement.replaceChildren(
    element('h1', { textContent: course.title }),
    element('div', { className: 'toolbar' }, progressBar(summary),
      summary.nextLesson ? element('a', { href: `#/lesson/${summary.nextLesson.id}`, textContent: 'Học tiếp' }) : null),
    ...course.topics.map((topic) => section(topic.title, list(topic.lessons.map((lesson) => lessonRow(lesson))))),
  )
}

function statusPicker(lessonId) {
  return element('div', { className: 'picker' }, ...Object.entries(statusLabels).map(([status, label]) => {
    const button = element('button', { type: 'button', textContent: label, ariaPressed: String(statusOf(lessonId) === status) })
    button.onclick = () => setLessonStatus(lessonId, status)
    return button
  }))
}

function noteEditor(lessonId) {
  const entry = progress.lessons[lessonId] ?? { status: 'todo', note: '' }
  const textarea = element('textarea', { id: 'note', rows: 6, value: entry.note ?? '', placeholder: 'Viết lại ý chính bằng lời của mình' })
  const state = element('span', { className: 'muted', role: 'status' })
  textarea.oninput = () => {
    state.textContent = 'Đang gõ…'
    clearTimeout(textarea.saveTimer)
    textarea.saveTimer = setTimeout(() => {
      progress.lessons[lessonId] = { status: statusOf(lessonId), note: textarea.value, updatedAt: new Date().toISOString() }
      saveProgress()
      state.textContent = 'Đã lưu'
    }, 800)
  }
  textarea.onblur = () => {
    clearTimeout(textarea.saveTimer)
    progress.lessons[lessonId] = { status: statusOf(lessonId), note: textarea.value, updatedAt: new Date().toISOString() }
    saveProgress()
  }
  return element('section', { className: 'note' }, element('label', { htmlFor: 'note', textContent: 'Ghi chú ' }), state, textarea)
}

async function renderLesson(context) {
  const response = await fetch(`${base}/lessons/${context.lesson.id}.json`)
  if (!response.ok) throw new Error(`Không tải được bài: HTTP ${response.status}`)
  const { html } = await response.json()
  if (location.hash !== `#/lesson/${context.lesson.id}`) return
  const link = (target, label) => target ? element('a', { href: `#/lesson/${target.id}`, textContent: `${label}: ${target.title}` }) : element('span')
  mainElement.replaceChildren(
    element('p', { className: 'muted' }, element('a', { href: `#/course/${context.course.id}`, textContent: context.course.title }), ` / ${context.topic.title}`),
    statusPicker(context.lesson.id),
    element('article', { innerHTML: html }),
    noteEditor(context.lesson.id),
    element('nav', { className: 'pager' }, link(context.previous, 'Bài trước'), link(context.next, 'Bài sau')),
  )
}

function renderSearch(query) {
  const words = withoutMarks(query).split(/\s+/)
  const isMatch = (text) => { const target = withoutMarks(text); return words.every((word) => target.includes(word)) }
  const foundCourses = courses.filter((course) => isMatch(course.title))
  const foundLessons = [...lessonContexts.values()].filter(({ lesson }) => isMatch(lesson.title))
  mainElement.replaceChildren(
    section(`Khóa (${foundCourses.length})`, list(foundCourses.map(courseRow))),
    section(`Bài (${foundLessons.length})`, list(foundLessons.slice(0, 100).map(({ lesson, course }) => lessonRow(lesson, course.title)))),
  )
}

async function renderPage() {
  const query = searchInput.value.trim()
  if (query) return renderSearch(query)
  const [, page, id] = location.hash.match(/^#\/(course|lesson)\/([\w-]+)$/) ?? []
  const course = page === 'course' && courses.find((item) => item.id === id)
  const context = page === 'lesson' && lessonContexts.get(id)
  document.title = course ? course.title : context ? context.lesson.title : 'Khóa học'
  if (course) renderCourse(course)
  else if (context) await renderLesson(context)
  else renderHome()
}

loadProgress()
searchInput.oninput = renderPage
addEventListener('hashchange', () => { searchInput.value = ''; renderPage(); scrollTo(0, 0) })

try {
  const response = await fetch(`${base}/library.json`)
  if (!response.ok) throw new Error(`Không tải được danh sách: HTTP ${response.status}`)
  ;({ courses } = await response.json())
  for (const course of courses) {
    const ordered = course.topics.flatMap((topic) => topic.lessons.map((lesson) => ({ lesson, course, topic })))
    ordered.forEach((context, index) => lessonContexts.set(context.lesson.id, {
      ...context, previous: ordered[index - 1]?.lesson, next: ordered[index + 1]?.lesson,
    }))
  }
  await renderPage()
} catch (error) {
  showError(error.message)
}
