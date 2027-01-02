/** Đọc cấu trúc repo: ánh xạ đường dẫn, danh mục bài, lịch học, bộ thẻ. Không phụ thuộc VitePress. */
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

export const repoRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
export const githubUrl = 'https://github.com/pkucpkam/daily-engineering-lab'

/** Không đưa lên web: ghi chú riêng, file cho người soạn, file mẫu, và BRIEF (lộ nguyên nhân sự cố). */
export const excludedPages = [
  '**/node_modules/**', '**/target/**', '**/my-notes.md', 'weekly-log/**', '**/templates/**',
  'docs/AGENT-PROMPT.md', '**/incident-labs/*/BRIEF.md', 'website/*.md', 'tools/**', 'course-tracker/**',
]

export function isExcluded(file: string): boolean {
  return excludedPages.some((pattern) => path.posix.matchesGlob(file, pattern))
}

/** Đáp án và gợi ý: phải bấm xác nhận mới xem được, và không xuất hiện trong tìm kiếm. */
export function isSpoiler(file: string): boolean {
  return /(^|\/)(solutions?|hints)\.md$/.test(file) || /\/lab\/solutions\//.test(file)
}

/** Đường dẫn file trong repo → đường dẫn trang trên web. */
export function pagePath(file: string): string {
  if (file === 'README.md') return 'gioi-thieu.md'
  if (file.startsWith('website/pages/')) return file.slice('website/pages/'.length)
  const directory = path.posix.dirname(file)
  const name = path.posix.basename(file)
  const mapped = name === 'README.md' ? 'index.md' : /^[\w.-]+$/.test(name) ? name : `${slugify(name.slice(0, -3))}.md`
  return directory === '.' ? mapped : `${directory}/${mapped}`
}

function slugify(text: string): string {
  return text.normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/gi, 'd')
    .toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '')
}

export function pageUrl(file: string): string {
  return `/${pagePath(file)}`.replace(/(index)?\.md$/, '')
}

/** Đổi link trong Markdown (viết cho GitHub) thành link trên web; thứ không có trang thì trỏ về GitHub. */
export function resolveLink(href: string, fromFile: string): string {
  if (/^([a-z][a-z0-9+.-]*:|#|\/\/)/i.test(href)) return href
  const [rawTarget, anchor] = href.split('#')
  const suffix = anchor ? `#${anchor}` : ''
  let target = path.posix.normalize(path.posix.join(path.posix.dirname(fromFile), decodeURIComponent(rawTarget)))
  target = target.replace(/\/$/, '')
  const absolute = path.join(repoRoot, target)
  if (!fs.existsSync(absolute)) return href
  if (fs.statSync(absolute).isDirectory()) {
    const readme = target === '.' ? 'README.md' : `${target}/README.md`
    if (!fs.existsSync(path.join(repoRoot, readme)) || isExcluded(readme)) return `${githubUrl}/tree/main/${encodeURI(target)}`
    target = readme
  }
  if (!target.endsWith('.md') || isExcluded(target)) return `${githubUrl}/blob/main/${encodeURI(target)}${suffix}`
  return `/${pagePath(target)}${suffix}`
}

// ---------------------------------------------------------------- Danh mục

export interface Lesson {
  id: string
  title: string
  url: string
  /** Thư mục (bài học, incident) hoặc file (pattern, quyết định, system design) trong repo. */
  source: string
  phase: string
  topic: string
}

export interface Topic {
  id: string
  title: string
  url: string
  directory: string
  axis: string
}

const axes: Record<string, string> = {
  '00-foundations': 'Nền tảng',
  '01-software-engineering': 'Software Engineering',
  '02-devops-and-cloud': 'DevOps & Cloud',
  '03-production-troubleshooting': 'Xử lý sự cố',
}

const read = (file: string) => fs.readFileSync(path.join(repoRoot, file), 'utf8').replaceAll('\r\n', '\n')

export function loadCurriculum(): { topics: Topic[]; lessons: Lesson[] } {
  const text = read('CURRICULUM.md')
  const topics = [...text.matchAll(/^\| \*\*([A-Z]+)\*\* \| \[(.+?)\]\((.+?)\/README\.md\)/gm)].map(([, id, title, directory]) => ({
    id, title, directory, url: `/${directory}/`, axis: axes[directory.split('/')[0]],
  }))
  // Mục 2 của CURRICULUM có đúng một dòng cho mỗi bài, kèm giai đoạn; mục 1 lặp lại cùng danh sách.
  const lessons = [...text.matchAll(/^\| ([A-Z]+-\d+) \| \[(.+)\]\((.+?)\) \| (Năm \d · Q\d|Quý 0.*?) \|/gm)].map(([, id, title, link, phase]) => {
    const target = link.replace(/\/$/, '')
    const file = target.endsWith('.md') ? target : `${target}/README.md`
    return { id, title: title.replaceAll('`', ''), url: pageUrl(file), source: file.replace(/\/README\.md$/, ''), phase, topic: id.split('-')[0] }
  })
  return { topics, lessons }
}

// ---------------------------------------------------------------- Lịch học

export interface Week {
  number: number
  startsOn: string
  stage: number
  deep: string[]
  light: string[]
  incidents: string[]
  /** Việc thực hành không gắn với bài nào, ví dụ một mốc của project. */
  task: string
  hours: number
  /** Tuần đệm: không có bài mới, dùng để trả nợ và tự kiểm tra. */
  buffer: boolean
}

export interface Stage {
  title: string
  goal: string
  exit: string
}

export function loadPlan(): { stages: Stage[]; weeks: Week[] } {
  const schedule = read('STUDY-PLAN.md').split(/^## 4\. .*$/m)[1].split(/^## 5\. /m)[0]
  const stages: Stage[] = []
  const weeks: Week[] = []
  const ids = (cell: string) => [...cell.matchAll(/\[([A-Z]+-\d+)\]/g)].map((match) => match[1])
  for (const section of schedule.split(/^### /m).slice(1)) {
    const plain = (label: string) => (section.match(new RegExp(`^\\*\\*${label}:\\*\\* (.*)$`, 'm'))?.[1] ?? '').replace(/\[(.+?)\]\(.+?\)/g, '$1')
    stages.push({ title: section.split('\n')[0].trim(), goal: plain('Mục tiêu'), exit: plain('Qua chặng khi') })
    for (const [, number, date, deep, light, practice, hours] of section.matchAll(/^\| (\d+) \| (\S+) \| (.*?) \| (.*?) \| (.*?) \| ([\d.]+|—) \|/gm)) {
      const task = practice.split('<br>').filter((part) => !/^\[INC-/.test(part) && !/^(Lab của bài học kỹ|—)?$/.test(part.trim())).join('; ')
      weeks.push({
        number: Number(number), startsOn: date, stage: stages.length - 1,
        deep: ids(deep), light: ids(light), incidents: ids(practice).filter((id) => id.startsWith('INC-')),
        task: task.replace(/\[(.+?)\]\(.+?\)/g, '$1').replaceAll('**', '').replaceAll('`', ''), hours: Number(hours) || 0, buffer: deep.includes('Tuần đệm'),
      })
    }
  }
  return { stages, weeks }
}

// ---------------------------------------------------------------- Thẻ ôn tập

export interface Card {
  id: string
  topic: string
  /** Trống với câu hỏi tổng hợp của cả chủ đề. */
  lessonId?: string
  front: string
  back: string
}

export function loadCards(renderMath: (html: string) => string): Card[] {
  const topicOf = Object.fromEntries(loadCurriculum().topics.map((topic) => [path.posix.basename(topic.directory), topic.id]))
  return read('docs/flashcards/daily-engineering-lab.txt').split('\n')
    .filter((line) => line && !line.startsWith('#'))
    .map((line) => {
      const [id, , front, back, tags] = line.split('\t')
      const [group, owner] = tags.split(' ')
      const isSummary = group === 'tong-hop'
      return {
        id,
        topic: isSummary ? topicOf[owner] : group,
        lessonId: isSummary ? undefined : owner,
        // Trang ôn tập tự hiện tên bài, nên bỏ dòng tiêu đề dành cho Anki.
        front: renderMath(front.replace(/^<b>.*?<\/b><br><br>/, '')),
        back: renderMath(back),
      }
    })
}
