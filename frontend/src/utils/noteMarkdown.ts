import { Marked } from 'marked'
import createDOMPurify from 'dompurify'

const sanitizer = createDOMPurify(window)
sanitizer.addHook('uponSanitizeAttribute', (_node, data) => {
  if (data.attrName !== 'href' && data.attrName !== 'src') return
  try {
    const protocol = new URL(data.attrValue, 'https://notes.invalid/').protocol
    const allowed = protocol === 'http:' || protocol === 'https:' || (data.attrName === 'href' && protocol === 'mailto:')
    if (!allowed) data.keepAttr = false
  } catch { data.keepAttr = false }
})
sanitizer.addHook('afterSanitizeAttributes', node => {
  if (node.tagName === 'A' && node.hasAttribute('href')) {
    node.setAttribute('target', '_blank')
    node.setAttribute('rel', 'noopener noreferrer')
  }
})

function escapeHtml(text: string) {
  return text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;').replace(/'/g, '&#39;')
}

const markdown = new Marked({
  gfm: true,
  breaks: true,
  // Notes are Markdown, not executable HTML. Show raw HTML literally.
  renderer: { html: ({ text }) => escapeHtml(text) },
})

/** Display-only conversion: never replace the stored Markdown with this HTML. */
export function renderNoteMarkdown(source: string): string {
  let html: string
  try {
    html = markdown.parse(source, { async: false })
  } catch {
    // Unusually deep/malformed input must not make the note inaccessible.
    html = `<pre>${escapeHtml(source)}</pre>`
  }
  return sanitizer.sanitize(html, {
    ALLOWED_TAGS: ['p', 'br', 'hr', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'ul', 'ol', 'li', 'blockquote', 'pre', 'code', 'em', 'strong', 'del', 'table', 'thead', 'tbody', 'tr', 'th', 'td', 'a', 'img', 'input'],
    ALLOWED_ATTR: ['href', 'src', 'alt', 'title', 'class', 'align', 'start', 'type', 'checked', 'disabled'],
    ALLOW_DATA_ATTR: false,
    ALLOW_ARIA_ATTR: false,
  })
}
