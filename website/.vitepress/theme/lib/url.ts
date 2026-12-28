/** Đường dẫn trang từ relativePath của VitePress, cùng dạng với url trong danh mục. */
export function pageUrlOf(relativePath: string): string {
  return `/${relativePath}`.replace(/(index)?\.md$/, '')
}
