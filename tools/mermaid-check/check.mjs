// Kiểm tra cú pháp mọi khối ```mermaid trong repo.
// Chạy: cd tools/mermaid-check && npm ci && npm run check
import fs from 'node:fs';
import path from 'node:path';
import { JSDOM } from 'jsdom';

// Mermaid cần DOM ngay khi được nạp, nên phải dựng trước rồi mới import động.
const { window } = new JSDOM('<body></body>');
globalThis.window = window;
globalThis.document = window.document;
const { default: mermaid } = await import('mermaid');
mermaid.initialize({ startOnLoad: false });

const root = path.resolve(process.argv[2] ?? '.');
const skippedDirs = new Set(['.git', 'target', 'node_modules']);

function* markdownFiles(directory) {
  for (const entry of fs.readdirSync(directory, { withFileTypes: true })) {
    const fullPath = path.join(directory, entry.name);
    if (entry.isDirectory()) {
      if (!skippedDirs.has(entry.name)) yield* markdownFiles(fullPath);
    } else if (entry.name.endsWith('.md')) {
      yield fullPath;
    }
  }
}

let total = 0;
let invalid = 0;
for (const file of markdownFiles(root)) {
  const text = fs.readFileSync(file, 'utf8').replaceAll('\r', '');
  for (const match of text.matchAll(/^```mermaid\n([\s\S]*?)^```/gm)) {
    total++;
    try {
      await mermaid.parse(match[1]);
    } catch (error) {
      invalid++;
      const line = text.slice(0, match.index).split('\n').length;
      console.error(`${path.relative(root, file)}:${line}: ${String(error.message).split('\n').slice(0, 3).join(' | ')}`);
    }
  }
}
console.log(`Đã kiểm tra ${total} sơ đồ, ${invalid} lỗi`);
process.exit(invalid ? 1 : 0);
