import { describe, expect, it } from 'vitest'
import { renderNoteMarkdown } from './noteMarkdown'

function render(source: string) {
  const element = document.createElement('div')
  element.innerHTML = renderNoteMarkdown(source)
  return element
}

describe('safe note Markdown preview', () => {
  it('renders common Markdown, Chinese text, soft breaks and GFM tables/tasks', () => {
    const view = render('# 标题\n\n**加粗** 与 *斜体*\n第二行\n\n> 引用\n\n- 列表\n- [x] 完成\n\n| 名称 | 状态 |\n| --- | --- |\n| 笔记 | 完成 |\n\n```ts\nconst n = 1 < 2\n```\n\n[链接](https://example.com)\n\n![示例](https://example.com/image.png)')
    expect(view.querySelector('h1')?.textContent).toBe('标题')
    expect(view.querySelector('strong')?.textContent).toBe('加粗')
    expect(view.querySelector('em')?.textContent).toBe('斜体')
    expect(view.querySelector('br')).not.toBeNull()
    expect(view.querySelector('blockquote')?.textContent).toContain('引用')
    expect(view.querySelectorAll('li')).toHaveLength(2)
    expect(view.querySelector<HTMLInputElement>('input')?.disabled).toBe(true)
    expect(view.querySelector('td')?.textContent).toBe('笔记')
    expect(view.querySelector('pre code')?.textContent).toBe('const n = 1 < 2\n')
    expect(view.querySelector('a')?.getAttribute('href')).toBe('https://example.com')
    expect(view.querySelector('a')?.getAttribute('rel')).toBe('noopener noreferrer')
    expect(view.querySelector('img')?.getAttribute('alt')).toBe('示例')
  })

  it('keeps HTML, event handlers, forms and SVG as inert text', () => {
    const attack = '<script>alert(1)</script>\n<img src=x onerror=alert(1)>\n<svg onload=alert(1)></svg>\n<form id=app><input name=location></form>'
    const view = render(attack)
    expect(view.querySelector('script,img,svg,form,input,[onerror],[onload],[id],[name]')).toBeNull()
    expect(view.textContent).toContain('<script>alert(1)</script>')
  })

  it('removes dangerous URLs from Markdown links and images', () => {
    for (const url of ['javascript:alert%281%29', 'jav&#x61;script:alert%281%29', 'data:text/html;base64,PHNjcmlwdD4=']) {
      const view = render(`[危险](${url}) ![危险](${url})`)
      expect(view.querySelector('a')?.hasAttribute('href')).toBe(false)
      expect(view.querySelector('img')?.hasAttribute('src')).toBe(false)
    }
  })

  it('handles empty and maximum-length notes without changing the source', () => {
    expect(renderNoteMarkdown('')).toBe('')
    const source = '长正文'.repeat(33333) + '终'
    expect(source.length).toBe(100000)
    expect(render(source).textContent?.trim()).toBe(source)
  })
})
