import { readFileSync } from 'node:fs'
import { expect, it } from 'vitest'

// Keep filesystem-only checks outside the browser TypeScript project. Vitest
// replaces CSS imports with empty modules, so check the actual source files.
it('retains the restored study/jobs styles and isolates dashboard additions', () => {
  const styles = readFileSync('src/styles.css', 'utf8')
  const dashboardStyles = readFileSync('src/views/dashboard.css', 'utf8')
  for (const selector of ['.study-direction-group', '.study-direction-toggle', '.study-plan-card',
    '.study-plan-stack.is-collapsed', '.study-overview', '.study-plan-ghost',
    '.jobs-list-page .action-button--icon', '.board-page-embedded .board-grid']) {
    expect(styles, `missing restored selector: ${selector}`).toContain(selector)
  }
  expect(styles).not.toContain('.todo-row')
  expect(dashboardStyles).toContain('.todo-row')
  expect(dashboardStyles).not.toContain('.study-direction-group')
  expect(dashboardStyles).not.toContain('.jobs-list-page')
})
