import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import taskLists from 'markdown-it-task-lists'
import { defineConfig, type DefaultTheme } from 'vitepress'
import { excludedPages, githubUrl, isSpoiler, loadCards, loadCurriculum, pagePath, repoRoot, type Lesson } from './content.ts'
import { githubFlavour, githubSlug, renderMathInHtml } from './markdown.ts'

const base = process.env.SITE_BASE ?? '/daily-engineering-lab/'
const { topics, lessons } = loadCurriculum()

/** Các trang con của một bài, theo thứ tự nên học. */
const tabFiles = [
  ['README.md', 'Lý thuyết'], ['exercises.md', 'Bài tập'], ['lab/README.md', 'Lab'],
  ['hints.md', 'Gợi ý'], ['solutions.md', 'Đáp án'], ['solution.md', 'Lời giải'],
] as const

function lessonContext(file: string) {
  const lesson = lessons.find(({ source }) => file === source || file.startsWith(`${source}/`))
  if (!lesson) return undefined
  const isDirectory = !lesson.source.endsWith('.md')
  const tabs = isDirectory
    ? tabFiles.filter(([name]) => fs.existsSync(path.join(repoRoot, lesson.source, name))).map(([name, label]) => ({
        label: lesson.topic === 'INC' && name === 'README.md' ? 'Đề bài' : label,
        url: `/${pagePath(`${lesson.source}/${name}`)}`.replace(/(index)?\.md$/, ''),
        spoiler: isSpoiler(name),
      }))
    : []
  return { id: lesson.id, title: lesson.title, topic: lesson.topic, tabs }
}

function sidebar(): DefaultTheme.SidebarMulti {
  const item = (lesson: Lesson) => ({ text: `<span class="lesson-id" data-lesson="${lesson.id}">${lesson.id}</span> ${lesson.title.replaceAll('<', '&lt;')}`, link: lesson.url })
  const byTopic = topics.map((topic) => [topic.url, [
    { text: topic.title, items: [{ text: 'Hướng học và danh mục', link: topic.url }, ...lessons.filter((lesson) => lesson.topic === topic.id).map(item)] },
  ]])
  const axisNames = [...new Set(topics.map((topic) => topic.axis))]
  const overview = [
    { text: 'Tổng quan', items: [
      { text: 'Giới thiệu', link: '/gioi-thieu' }, { text: 'Cách học', link: '/docs/HOW-TO-LEARN' },
      { text: 'Lịch học theo tuần', link: '/STUDY-PLAN' }, { text: 'Lộ trình 3 năm', link: '/ROADMAP' },
      { text: 'Danh mục đầy đủ', link: '/CURRICULUM' }, { text: 'Project', link: '/04-projects/' }, { text: 'Khóa học LearningVN', link: '/docs/LEARNINGVN' },
    ] },
    ...axisNames.map((axis) => ({ text: axis, collapsed: true, items: topics.filter((topic) => topic.axis === axis).map((topic) => ({ text: topic.title, link: topic.url })) })),
  ]
  return Object.fromEntries([...byTopic, ['/', overview]])
}

/** Bộ thẻ khá nặng nên không gộp vào mã của trang; trang ôn tập tự tải khi mở. */
function cardsAsset() {
  const json = () => JSON.stringify(loadCards(renderMathInHtml))
  return {
    name: 'flashcards-json',
    configureServer(server: any) {
      server.middlewares.use(`${base}cards.json`, (_request: any, response: any) => {
        response.setHeader('Content-Type', 'application/json; charset=utf-8')
        response.end(json())
      })
    },
    generateBundle(this: any, _options: any, _bundle: any) {
      if (this.environment?.name !== 'ssr') this.emitFile({ type: 'asset', fileName: 'cards.json', source: json() })
    },
  }
}

/** Tài liệu nằm ngoài website/, nên từ đó không tự tìm thấy node_modules/vue: tìm hộ như thể file ở trong website/. */
function resolveVueForDocs() {
  const insideWebsite = fileURLToPath(import.meta.url)
  return {
    name: 'resolve-vue-for-docs',
    enforce: 'pre' as const,
    resolveId(this: any, source: string, importer: string | undefined, options: any) {
      if (!/^vue(\/|$)/.test(source) || !importer?.split('?')[0].endsWith('.md')) return
      return this.resolve(source, insideWebsite, { ...options, skipSelf: true })
    },
  }
}

/** Chỉ tìm trong lý thuyết, để chỉ mục đủ nhẹ khi học trên điện thoại. Bài tập và lab mở từ đầu trang của bài. */
function isSearchable(file: string): boolean {
  return !isSpoiler(file) && !/(^|\/)exercises\.md$|\/lab\/|^website\/|^(CURRICULUM|STUDY-PLAN)\.md$/.test(file)
}

/** Tìm được cả khi gõ không dấu. VitePress chép nguyên văn hàm này sang trình duyệt, nên không dùng biến bên ngoài. */
const withoutMarks = (term: string) => term.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/g, 'd')

export default defineConfig({
  lang: 'vi',
  title: 'Daily Engineering Lab',
  description: 'Giáo trình tự học Software Engineering và DevOps: lý thuyết, lab, sự cố, ôn tập.',
  base,
  srcDir: '..',
  srcExclude: excludedPages,
  rewrites: (file) => pagePath(file),
  cleanUrls: true,
  // Cấu hình và danh sách trang nằm trong file riêng thay vì lặp lại trong gần một nghìn file HTML.
  metaChunk: true,
  head: [['link', { rel: 'icon', type: 'image/svg+xml', href: `data:image/svg+xml,${encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 32 32"><rect width="32" height="32" rx="7" fill="#0b6b50"/><path d="M12 6h8M13.5 6v8L7.5 24a1.6 1.6 0 0 0 1.4 2.4h14.2a1.6 1.6 0 0 0 1.4-2.4l-6-10V6" fill="none" stroke="#fff" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/></svg>')}` }]],
  markdown: {
    // Tắt cú pháp {.class}: nó nuốt mất phần {...} ở cuối công thức.
    attrs: { disable: true },
    anchor: { slugify: githubSlug },
    toc: { slugify: githubSlug },
    headers: { slugify: githubSlug },
    config(md) {
      md.use(taskLists)
      md.use(githubFlavour)
    },
  },
  transformPageData(page) {
    const lesson = lessonContext(page.filePath)
    if (lesson) page.frontmatter.lesson = lesson
    if (isSpoiler(page.filePath)) page.frontmatter.spoiler = true
  },
  vite: {
    plugins: [resolveVueForDocs(), cardsAsset()],
    server: { fs: { allow: [repoRoot] } },
    build: { chunkSizeWarningLimit: 3000 },
  },
  themeConfig: {
    nav: [
      { text: 'Tuần này', link: '/' },
      { text: 'Chủ đề', items: [...new Set(topics.map((topic) => topic.axis))].map((axis) => ({ text: axis, items: topics.filter((topic) => topic.axis === axis).map((topic) => ({ text: topic.title, link: topic.url })) })) },
      { text: 'Khóa LearningVN', link: '/docs/LEARNINGVN' },
      { text: 'Ôn thẻ', link: '/on-tap' },
      { text: 'Tiến độ', link: '/tien-do' },
      { text: 'Cách học', link: '/docs/HOW-TO-LEARN' },
    ],
    sidebar: sidebar(),
    socialLinks: [{ icon: 'github', link: githubUrl }],
    editLink: { pattern: `${githubUrl}/edit/main/:path`, text: 'Sửa trang này trên GitHub' },
    outline: { level: [2, 3], label: 'Trong trang này' },
    docFooter: { prev: 'Bài trước', next: 'Bài sau' },
    darkModeSwitchLabel: 'Giao diện', lightModeSwitchTitle: 'Chuyển sang nền sáng', darkModeSwitchTitle: 'Chuyển sang nền tối',
    sidebarMenuLabel: 'Danh sách bài', returnToTopLabel: 'Lên đầu trang', skipToContentLabel: 'Tới nội dung chính',
    notFound: { title: 'Không có trang này', quote: 'Bài có thể đã đổi đường dẫn. Thử tìm theo mã bài, ví dụ DB-10.', linkLabel: 'Về trang tuần này', linkText: 'Về trang tuần này' },
    search: {
      provider: 'local',
      options: {
        _render(source, env, md) {
          const html = md.render(source, env)
          if (!isSearchable(env.relativePath)) return ''
          // Bỏ khối code và sơ đồ: chúng chiếm phần lớn dung lượng chỉ mục mà hiếm khi là thứ cần tìm.
          return html.replace(/<pre[\s>].*?<\/pre>|<MermaidDiagram[^>]*>/gs, '')
        },
        miniSearch: { options: { processTerm: withoutMarks }, searchOptions: { processTerm: withoutMarks, fuzzy: 0.1, prefix: true, boost: { title: 4, titles: 2, text: 1 } } },
        translations: {
          button: { buttonText: 'Tìm bài', buttonAriaLabel: 'Tìm bài' },
          modal: {
            displayDetails: 'Hiện đoạn trích', resetButtonTitle: 'Xóa', backButtonTitle: 'Đóng', noResultsText: 'Không thấy kết quả cho',
            footer: { selectText: 'mở', navigateText: 'di chuyển', closeText: 'đóng' },
          },
        },
      },
    },
  },
})
