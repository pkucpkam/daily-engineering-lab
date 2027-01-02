import fs from 'node:fs'
import path from 'node:path'
import crypto from 'node:crypto'
import { createMarkdownRenderer } from 'vitepress'

const repoRoot = path.resolve(import.meta.dirname, '..')
const outputRoot = path.join(repoRoot, 'course-tracker', 'output')
const publicRoot = path.join(repoRoot, 'public', 'khoa-hoc')
const lessonRoot = path.join(publicRoot, 'lessons')

const id = (value) => {
  const hash = crypto.createHash('sha256').update(value).digest('hex')
  return `${hash.slice(0, 8)}-${hash.slice(8, 12)}-5${hash.slice(13, 16)}-${hash.slice(16, 20)}-${hash.slice(20, 32)}`
}

fs.rmSync(publicRoot, { recursive: true, force: true })
fs.mkdirSync(lessonRoot, { recursive: true })

const md = await createMarkdownRenderer(repoRoot)
const courses = []
let lessonCount = 0

for (const directory of fs.readdirSync(outputRoot, { withFileTypes: true }).filter((entry) => entry.isDirectory()).map((entry) => entry.name).sort()) {
  const courseRoot = path.join(outputRoot, directory)
  const manifestPath = path.join(courseRoot, 'manifest.json')
  if (!fs.existsSync(manifestPath)) continue

  const manifest = JSON.parse(fs.readFileSync(manifestPath, 'utf8'))
  const customRoot = path.join(courseRoot, 'custom')
  if (!fs.existsSync(customRoot)) continue

  const courseId = id(`course:${directory}`)
  const topics = []
  let manifestIndex = 0

  for (const topicDirectory of fs.readdirSync(customRoot, { withFileTypes: true })
    .filter((entry) => entry.isDirectory()).map((entry) => entry.name).sort()) {
    const topicRoot = path.join(customRoot, topicDirectory)
    const files = fs.readdirSync(topicRoot, { withFileTypes: true })
      .filter((entry) => entry.isFile() && entry.name.endsWith('.md'))
      .map((entry) => entry.name)
      .sort()

    if (!files.length) continue
    const manifestLesson = manifest.lessons[manifestIndex]
    const topicTitle = manifestLesson?.topic ?? topicDirectory.replace(/^\d+-/, '').replaceAll('-', ' ')
    let topic = topics.find((item) => item.title === topicTitle)
    if (!topic) {
      topic = { title: topicTitle, lessons: [] }
      topics.push(topic)
    }

    for (const fileName of files) {
      const sourcePath = path.join(topicRoot, fileName)
      const lessonInfo = manifest.lessons[manifestIndex]
      if (!lessonInfo) break
      const lessonId = id(`lesson:${directory}:${manifestIndex}:${fileName}`)
      const source = fs.readFileSync(sourcePath, 'utf8')
      const html = md.render(source, { realPath: sourcePath, path: sourcePath })
      fs.writeFileSync(path.join(lessonRoot, `${lessonId}.json`), JSON.stringify({ html, file: path.relative(repoRoot, sourcePath).replaceAll(path.sep, '/') }))
      topic.lessons.push({ id: lessonId, title: lessonInfo.lesson })
      manifestIndex++
      lessonCount++
    }
  }

  if (topics.length) courses.push({ id: courseId, title: manifest.roadmap.title, topics })
}

fs.writeFileSync(path.join(publicRoot, 'library.json'), JSON.stringify({ courses }))
fs.copyFileSync(path.join(import.meta.dirname, '..', 'course-tracker', 'web', 'style.css'), path.join(publicRoot, 'style.css'))

console.log(`Da xuat ${courses.length} khoa va ${lessonCount} bai vao public/khoa-hoc`)
