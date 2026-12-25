import { describe, expect, it } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import { safeEntry, workspaceForPath } from './workspaces'

describe('工作區與登入返回入口', () => {
  const known = (path: string) => ['/', '/board/today', '/card/75', '/works/3', '/overview'].includes(path)

  it('保留合法原目標的查詢與段落位置', () => {
    expect(safeEntry('/card/75?from=all&theme=all#content', known)).toBe('/card/75?from=all&theme=all#content')
    expect(safeEntry('/works/3?from=%2Fexperiments%2F4#focus', known)).toBe('/works/3?from=%2Fexperiments%2F4#focus')
  })

  it('拒絕外站、無效路由、登入循環與退場入口', () => {
    for (const value of [undefined, null, ['/works/3'], 'https://example.com', '//example.com', '/\\example.com', '/login', '/register', '/logout', '/goals/1', '/issues', '/board/goals', '/unknown', '/../login']) {
      expect(safeEntry(value, known)).toBe('/board/today')
    }
  })

  const router = createRouter({ history: createMemoryHistory(), routes: [
    '/login', '/register', '/logout', '/goals/:id?', '/issues/:id?', '/board/goals', '/card/:id',
  ].map(path => ({ path, component: {} })) })
  const matched = (path: string) => router.resolve(path).matched.length > 0

  it.each(['/login', '/LOGIN', '/Register', '/LOGOUT', '/Goals/1', '/ISSUES/3', '/BOARD/GOALS'])(
    '實際路由可辨識 %s 時，仍拒絕認證與退場返回目標', target => {
      expect(matched(target)).toBe(true)
      expect(safeEntry(target, matched)).toBe('/board/today')
    },
  )

  it('合法路由仍保留原本大小寫、參數與段落', () => {
    expect(safeEntry('/CARD/75?from=all&theme=MyTheme#Content', matched))
      .toBe('/CARD/75?from=all&theme=MyTheme#Content')
  })

  it.each([
    ['/board/today', 'collection'], ['/card/75', 'collection'], ['/overview/cards', 'collection'],
    ['/overview', 'studio'], ['/thinking', 'studio'], ['/thinking/8', 'studio'], ['/experiments/templates', 'studio'], ['/works/3', 'studio'], ['/treasures/2', 'studio'],
    ['/goals/1', 'common'], ['/login', 'common'],
  ])('%s 屬於 %s，兩個分頁各自按路徑判斷', (path, workspace) => {
    expect(workspaceForPath(path)).toBe(workspace)
  })
})
