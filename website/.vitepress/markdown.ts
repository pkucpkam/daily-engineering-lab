/** Cho Markdown viết theo kiểu GitHub hiển thị đúng trên VitePress. */
import katex from 'katex'
import type MarkdownIt from 'markdown-it'
import path from 'node:path'
import { repoRoot, resolveLink } from './content.ts'

/** Giống cách GitHub tạo anchor (giữ dấu tiếng Việt), để link #muc-luc có sẵn trong bài vẫn chạy. */
export function githubSlug(heading: string): string {
  return heading.trim().toLowerCase().replace(/[^\p{L}\p{N}\p{M}\s_-]/gu, '').replace(/\s/g, '-')
}

/**
 * Tài liệu vừa có công thức ($O(n)$) vừa có tiền ($15/tháng). Coi là công thức khi: đứng tách khỏi chữ và số,
 * không có khoảng trắng sát dấu $, và bên trong không có chữ tiếng Việt hay dấu nhấn đậm.
 */
export function looksLikeMath(source: string): boolean {
  if (!source || /^\s|\s$|\*\*/.test(source)) return false
  const withoutText = source.replace(/\\text\{[^}]*\}/g, '')
  if (/[À-ỹĐđ|]/.test(withoutText)) return false
  return /[\\^_=<>+]/.test(source) || /^[A-Za-z]$/.test(source) || /^[A-Za-z]\(.*\)$/.test(source) || /^[\d.,\s()/*-]+$/.test(source)
}

function renderFormula(source: string, displayMode = false): string {
  return katex.renderToString(source, { displayMode, throwOnError: false, output: 'html', strict: false })
}

/** Dùng cho HTML có sẵn (thẻ ôn tập); bỏ qua phần nằm trong <code> và <pre>. */
export function renderMathInHtml(html: string): string {
  const unescape = (text: string) => text.replaceAll('&lt;', '<').replaceAll('&gt;', '>').replaceAll('&amp;', '&')
  return html.split(/(<pre>.*?<\/pre>|<code>.*?<\/code>)/s).map((part, index) => index % 2 ? part
    : part.replace(/(?<![\w$])\$([^$<>]+)\$(?![\w$])/g, (whole, source) => looksLikeMath(unescape(source)) ? renderFormula(unescape(source)) : whole),
  ).join('')
}

const pageComponents = ['WeekView', 'FlashCards', 'ProgressPage']
const htmlTags = new Set([...pageComponents, ...'a b blockquote br center code dd del details div dl dt em h1 h2 h3 h4 hr i img ins kbd li mark ol p pre s small span strong sub summary sup table tbody td th thead tr u ul'.split(' ')])

function escapeUnknownTags(html: string): string {
  return html.replace(/<(\/?)([A-Za-z][\w.-]*)([^<>]*)>/g, (tag, slash, name, rest) =>
    htmlTags.has(name) || rest.includes('class="task-list-item-checkbox"') ? tag : `&lt;${slash}${name}${rest}&gt;`)
}

/** Vue coi {{ }} là biểu thức; trong tài liệu này đó luôn là cú pháp của Helm, GitHub Actions hoặc Jinja. */
const escapeMustache = (html: string) => html.replaceAll('{{', '&#123;&#123;')

/** Ngôn ngữ mà bộ tô màu cú pháp (Shiki) không có. */
const languageFallbacks: Record<string, string> = { promql: 'text', logql: 'text', gotemplate: 'yaml' }

export function githubFlavour(md: MarkdownIt): void {
  md.inline.ruler.before('escape', 'math_inline', (state, silent) => {
    const { src, pos } = state
    if (src[pos] !== '$') return false
    const display = src[pos + 1] === '$'
    const marker = display ? '$$' : '$'
    if (/[\w$]/.test(src[pos - 1] ?? '')) return false
    const start = pos + marker.length
    const end = src.indexOf(marker, start)
    if (end < 0 || /[\w$]/.test(src[end + marker.length] ?? '')) return false
    const source = src.slice(start, end)
    if (display ? !source.trim() : !looksLikeMath(source)) return false
    if (!silent) Object.assign(state.push('math', 'math', 0), { content: source, block: display })
    state.pos = end + marker.length
    return true
  })
  md.renderer.rules.math = (tokens, index) =>
    `<span v-pre class="${tokens[index].block ? 'math-block' : 'math'}">${renderFormula(tokens[index].content, tokens[index].block)}</span>`

  md.core.ruler.push('repo_links', (state) => {
    const file = path.relative(repoRoot, state.env.realPath ?? state.env.path ?? '').replaceAll(path.sep, '/')
    if (!file || file.startsWith('..')) return
    for (const token of state.tokens) {
      for (const child of token.children ?? []) {
        if (child.type === 'link_open') child.attrSet('href', resolveLink(child.attrGet('href') ?? '', file))
      }
    }
  })

  // Vue biên dịch HTML của trang, nên List<String> và {{ }} ngoài khối code phải được vô hiệu hóa.
  for (const rule of ['text', 'code_inline'] as const) {
    const render = md.renderer.rules[rule]!
    md.renderer.rules[rule] = (...args) => escapeMustache(render(...args))
  }
  md.renderer.rules.html_inline = (tokens, index) => escapeMustache(escapeUnknownTags(tokens[index].content))
  md.renderer.rules.html_block = (tokens, index) => escapeMustache(escapeUnknownTags(tokens[index].content))

  const fence = md.renderer.rules.fence!
  md.renderer.rules.fence = (tokens, index, ...rest) => {
    // Một file cũ còn nhãn khối code dạng ```id="k79h5l", không phải tên ngôn ngữ.
    const language = tokens[index].info.trim()
    tokens[index].info = language.startsWith('id="') ? 'text' : languageFallbacks[language] ?? tokens[index].info
    if (tokens[index].info.trim() !== 'mermaid') return fence(tokens, index, ...rest)
    return `<MermaidDiagram source="${encodeURIComponent(tokens[index].content)}" />`
  }
}
