import { QueryClient } from '@tanstack/vue-query'
import { QueryObserver } from '@tanstack/query-core'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { publishThinkingParts, refreshThinking } from './thinkingQueries'
import { captureAuthSession, invalidateAuthSession } from './authSession'
import type { ThinkingContent, ThinkingIssue, ThinkingMaterials, ThinkingPage } from '../types/thinking'

const api = vi.hoisted(() => ({ get: vi.fn() }))
vi.mock('./api/thinkingApi', () => ({ thinkingApi: api }))
const clients: QueryClient[] = []
const issue = (version: number, id = 7): ThinkingIssue => ({
  id, title: '議題', description: '', currentFocus: '', nextStep: '', conclusion: '', status: 'THINKING', domain: null,
  latestPreview: '版本 ' + version, latestCreatedAt: null, latestEditedAt: null, hasHistory: false, recordCount: version,
  infoVersion: version, contentVersion: version, counterVersion: version, materialsVersion: version, rowVersion: version,
  createdAt: '', updatedAt: '',
})
const client = () => {
  const value = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } })
  clients.push(value); return value
}
beforeEach(() => {
  localStorage.setItem('id', '1'); localStorage.setItem('token', 'account-a')
  invalidateAuthSession()
})
afterEach(() => { clients.splice(0).forEach(value => value.clear()); localStorage.clear(); vi.resetAllMocks() })

describe('議題快取的 session 與版本邊界', () => {
  it.each([
    ['info', 'counter', 'content'], ['info', 'content', 'counter'],
    ['counter', 'info', 'content'], ['counter', 'content', 'info'],
    ['content', 'info', 'counter'], ['content', 'counter', 'info'],
  ] as const)('資訊、計數與本文以 %s → %s → %s 完成時，各區段皆保留最新版本', async (...order) => {
    const cache = client(), base = issue(1), listKey = ['thinking', 'issues', {}]
    const info: ThinkingIssue = { ...base, title: '新標題', description: '新說明', currentFocus: '新現狀',
      nextStep: '新下一步', conclusion: '新結論', domain: { id: 2, name: '新領域' }, status: 'TRYING', infoVersion: 2, rowVersion: 2 }
    const counter: ThinkingIssue = { ...info, recordCount: 10, counterVersion: 2, rowVersion: 3 }
    const content: ThinkingContent = { historyText: '新本文', latestText: '新內容', latestCreatedAt: null,
      latestEditedAt: null, contentVersion: 2, rowVersion: 4 }
    cache.setQueryData(['thinking', 'issue', 7], base)
    cache.setQueryData<ThinkingPage>(listKey, { content: [issue(1, 8), base], page: 0, size: 20, totalElements: 2, totalPages: 1 })
    for (const part of order) {
      if (part === 'content') await publishThinkingParts(cache, 7, { content }, captureAuthSession())
      else await refreshThinking(cache, 7, part === 'info' ? info : counter)
    }
    api.get.mockRejectedValueOnce(new Error('補讀離線'))
    await expect(refreshThinking(cache, 7)).rejects.toThrow('補讀離線')
    const expected = { ...counter, latestText: content.latestText, latestPreview: content.latestText,
      hasHistory: true, contentVersion: 2, rowVersion: 4 }
    expect(cache.getQueryData(['thinking', 'issue', 7])).toEqual(expected)
    expect(cache.getQueryData<ThinkingPage>(listKey)?.content).toEqual([issue(1, 8), expected])
    await refreshThinking(cache, 7, base)
    expect(cache.getQueryData(['thinking', 'issue', 7])).toEqual(expected)
  })

  it.each(['refresh', 'parts'] as const)('%s 取消首次載入後，活躍列表會重新讀取並離開載入狀態', async mode => {
    const cache = client(), listKey = ['thinking', 'issues', { keyword: '另一範圍' }]
    const fresh: ThinkingPage = { content: [issue(3, 8)], page: 0, size: 20, totalElements: 1, totalPages: 1 }
    let resolveOld!: (value: ThinkingPage) => void
    const read = vi.fn().mockImplementationOnce(() => new Promise<ThinkingPage>(resolve => { resolveOld = resolve }))
      .mockResolvedValueOnce(fresh)
    const observer = new QueryObserver(cache, { queryKey: listKey, queryFn: read })
    const stop = observer.subscribe(() => {})
    try {
      expect(observer.getCurrentResult().isPending).toBe(true)
      if (mode === 'refresh') await refreshThinking(cache, 7, issue(3))
      else await publishThinkingParts(cache, 7, { materials: { version: 3, items: [] } }, captureAuthSession())
      await vi.waitFor(() => expect(observer.getCurrentResult().isSuccess).toBe(true))
      expect(read).toHaveBeenCalledTimes(2)
      resolveOld({ ...fresh, content: [issue(1, 8)] })
      await Promise.resolve(); await Promise.resolve()
      expect(observer.getCurrentResult().data).toEqual(fresh)
      expect(observer.getCurrentResult().fetchStatus).toBe('idle')
    } finally { stop() }
  })

  it.each(['refresh', 'parts'] as const)('%s 重新讀取失敗時，列表進入可重試的錯誤狀態', async mode => {
    const cache = client(), listKey = ['thinking', 'issues', { keyword: '首次載入' }]
    const read = vi.fn().mockImplementationOnce(() => new Promise<ThinkingPage>(() => {}))
      .mockRejectedValueOnce(new Error('列表離線'))
    const observer = new QueryObserver(cache, { queryKey: listKey, queryFn: read, retry: false })
    const stop = observer.subscribe(() => {})
    try {
      if (mode === 'refresh') await refreshThinking(cache, 7, issue(3))
      else await publishThinkingParts(cache, 7, { materials: { version: 3, items: [] } }, captureAuthSession())
      await vi.waitFor(() => expect(observer.getCurrentResult().isError).toBe(true))
      expect(observer.getCurrentResult().fetchStatus).toBe('idle')
      expect(read).toHaveBeenCalledTimes(2)
      const fresh: ThinkingPage = { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }
      read.mockResolvedValueOnce(fresh)
      await observer.refetch()
      expect(observer.getCurrentResult().data).toEqual(fresh)
    } finally { stop() }
  })

  it('已顯示的列表維持原排列，不因恢復其他列表而重新載入', async () => {
    const cache = client(), listKey = ['thinking', 'issues', {}]
    const page: ThinkingPage = { content: [issue(1, 8), issue(1)], page: 0, size: 20, totalElements: 2, totalPages: 1 }
    cache.setQueryData(listKey, page)
    let resolveOld!: (value: ThinkingPage) => void
    const read = vi.fn(() => new Promise<ThinkingPage>(resolve => { resolveOld = resolve }))
    const observer = new QueryObserver(cache, { queryKey: listKey, queryFn: read })
    const stop = observer.subscribe(() => {})
    try {
      await refreshThinking(cache, 7, issue(3))
      expect(read).toHaveBeenCalledTimes(1)
      resolveOld({ ...page, content: [issue(1), issue(1, 8)] })
      await Promise.resolve(); await Promise.resolve()
      const rows = observer.getCurrentResult().data!.content
      expect(rows.map(row => row.id)).toEqual([8, 7])
      expect(rows[1]?.recordCount).toBe(3)
    } finally { stop() }
  })

  it('沒有觀察者的空列表不會被預先讀取', async () => {
    const cache = client(), listKey = ['thinking', 'issues', { keyword: '未開啟範圍' }]
    const read = vi.fn(async (): Promise<ThinkingPage> => ({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }))
    const observer = new QueryObserver(cache, { queryKey: listKey, queryFn: read })
    try {
      await refreshThinking(cache, 7, issue(3))
      expect(read).not.toHaveBeenCalled()
      expect(cache.getQueryData(listKey)).toBeUndefined()
    } finally { observer.destroy() }
  })
  it('真正的詳情與列表查詢晚到時，不能覆蓋寫入成功的新版本', async () => {
    const cache = client(), listKey = ['thinking', 'issues', {}]
    cache.setQueryData(['thinking', 'issue', 7], issue(1))
    cache.setQueryData<ThinkingPage>(listKey, { content: [issue(1)], page: 0, size: 20, totalElements: 1, totalPages: 1 })
    let resolveDetail!: (value: ThinkingIssue) => void, resolveList!: (value: ThinkingPage) => void
    const detailRequest = cache.fetchQuery({ queryKey: ['thinking', 'issue', 7],
      queryFn: () => new Promise<ThinkingIssue>(done => { resolveDetail = done }) }).catch(() => undefined)
    const listRequest = cache.fetchQuery({ queryKey: listKey,
      queryFn: () => new Promise<ThinkingPage>(done => { resolveList = done }) }).catch(() => undefined)
    await refreshThinking(cache, 7, issue(3))
    resolveDetail(issue(2))
    resolveList({ content: [issue(2)], page: 0, size: 20, totalElements: 1, totalPages: 1 })
    await Promise.all([detailRequest, listRequest])
    await Promise.resolve()
    expect(cache.getQueryData<ThinkingIssue>(['thinking', 'issue', 7])?.rowVersion).toBe(3)
    expect(cache.getQueryData<ThinkingPage>(listKey)?.content[0]?.recordCount).toBe(3)
    expect(cache.getQueryState(['thinking', 'issue', 7])?.fetchStatus).toBe('idle')
  })

  it('取消查詢時也保留已手動保存的較新快取', async () => {
    const cache = client()
    cache.setQueryData(['thinking', 'issue', 7], issue(1))
    let resolve!: (value: ThinkingIssue) => void
    const pending = cache.fetchQuery({ queryKey: ['thinking', 'issue', 7],
      queryFn: () => new Promise<ThinkingIssue>(done => { resolve = done }) }).catch(() => undefined)
    cache.setQueryData(['thinking', 'issue', 7], issue(5))
    await refreshThinking(cache, 7, issue(3))
    resolve(issue(2)); await pending
    expect(cache.getQueryData<ThinkingIssue>(['thinking', 'issue', 7])?.rowVersion).toBe(5)
  })

  it('等待取消查詢期間若 session 改變，也不發布舊保存結果', async () => {
    const cache = client()
    const pending = refreshThinking(cache, 7, issue(3), captureAuthSession())
    invalidateAuthSession(); cache.clear()
    await pending
    expect(cache.getQueryCache().getAll()).toHaveLength(0)
  })

  it('套用保存回應後，舊內容與素材查詢及背景讀取失敗都不會回滾畫面', async () => {
    const cache = client(), session = captureAuthSession()
    cache.setQueryData(['thinking', 'issue', 7], issue(1))
    const before: ThinkingContent = { historyText: '舊本文', latestText: '原最新', latestCreatedAt: null, latestEditedAt: null,
      contentVersion: 1, rowVersion: 1 }
    const saved: ThinkingContent = { ...before, historyText: '已儲存本文', latestText: '😀'.repeat(601), contentVersion: 3, rowVersion: 3 }
    const materials: ThinkingMaterials = { version: 3, items: [{ id: 5, url: 'https://example.com/new', createdAt: '', updatedAt: '' }] }
    cache.setQueryData(['thinking', 'content', 7], before)
    cache.setQueryData(['thinking', 'materials', 7], { version: 1, items: [] })
    let resolveContent!: (value: ThinkingContent) => void, resolveMaterials!: (value: ThinkingMaterials) => void
    const contentRequest = cache.fetchQuery({ queryKey: ['thinking', 'content', 7],
      queryFn: () => new Promise<ThinkingContent>(done => { resolveContent = done }) }).catch(() => undefined)
    const materialRequest = cache.fetchQuery({ queryKey: ['thinking', 'materials', 7],
      queryFn: () => new Promise<ThinkingMaterials>(done => { resolveMaterials = done }) }).catch(() => undefined)
    await publishThinkingParts(cache, 7, { content: saved, materials }, session)
    resolveContent(before); resolveMaterials({ version: 1, items: [] })
    await Promise.all([contentRequest, materialRequest])
    api.get.mockRejectedValueOnce(new Error('保存後離線'))
    await expect(refreshThinking(cache, 7, undefined, session)).rejects.toThrow('保存後離線')
    expect(cache.getQueryData(['thinking', 'content', 7])).toEqual(saved)
    expect(cache.getQueryData(['thinking', 'materials', 7])).toEqual(materials)
    expect(cache.getQueryData<ThinkingIssue>(['thinking', 'issue', 7])).toMatchObject({
      hasHistory: true, latestPreview: '😀'.repeat(600) + '…', contentVersion: 3, materialsVersion: 3,
    })
    expect(cache.getQueryState(['thinking', 'issue', 7])?.isInvalidated).toBe(true)
  })

  it('較舊的完整資訊不覆蓋已保存的新素材版本', async () => {
    const cache = client()
    cache.setQueryData(['thinking', 'issue', 7], issue(1))
    await publishThinkingParts(cache, 7, { materials: { version: 3, items: [] } }, captureAuthSession())
    await refreshThinking(cache, 7, issue(1))
    expect(cache.getQueryData<ThinkingIssue>(['thinking', 'issue', 7])?.materialsVersion).toBe(3)
    expect(cache.getQueryData<ThinkingMaterials>(['thinking', 'materials', 7])?.version).toBe(3)
  })

  it('區段已有更新版本時，以已知的新內容同步摘要', async () => {
    const cache = client()
    cache.setQueryData(['thinking', 'issue', 7], issue(1))
    const known: ThinkingContent = { historyText: '較新的本文', latestText: '較新的最新內容', latestCreatedAt: null,
      latestEditedAt: null, contentVersion: 4, rowVersion: 4 }
    cache.setQueryData(['thinking', 'content', 7], known)
    cache.setQueryData(['thinking', 'materials', 7], { version: 4, items: [] })
    await publishThinkingParts(cache, 7, {
      content: { ...known, latestText: '較舊內容', contentVersion: 3, rowVersion: 3 },
      materials: { version: 3, items: [] },
    }, captureAuthSession())
    expect(cache.getQueryData<ThinkingIssue>(['thinking', 'issue', 7])).toMatchObject({
      contentVersion: 4, rowVersion: 4, latestText: known.latestText, materialsVersion: 4,
    })
  })
  it('切換帳號並清空後，延遲讀取不重建上一帳號快取', async () => {
    const cache = client()
    let resolve!: (value: ThinkingIssue) => void
    api.get.mockReturnValueOnce(new Promise<ThinkingIssue>(done => { resolve = done }))
    const request = refreshThinking(cache, 7)
    invalidateAuthSession(); cache.clear()
    localStorage.setItem('id', '2'); localStorage.setItem('token', 'account-b')
    resolve(issue(1)); await request
    expect(cache.getQueryData(['thinking', 'issue', 7])).toBeUndefined()
    expect(cache.getQueryCache().getAll()).toHaveLength(0)
  })

  it('同帳號、相同 token 的 demo 重設仍使舊請求失效', async () => {
    const cache = client()
    let resolve!: (value: ThinkingIssue) => void
    api.get.mockReturnValueOnce(new Promise<ThinkingIssue>(done => { resolve = done }))
    const request = refreshThinking(cache, 7)
    invalidateAuthSession(); cache.clear()
    resolve(issue(1)); await request
    expect(cache.getQueryData(['thinking', 'issue', 7])).toBeUndefined()
  })

  it('寫入請求開始時的 session 已過期時，不發布其成功結果', async () => {
    const cache = client(), session = captureAuthSession()
    invalidateAuthSession()
    await refreshThinking(cache, 7, issue(1), session)
    expect(cache.getQueryCache().getAll()).toHaveLength(0)
    expect(api.get).not.toHaveBeenCalled()
  })

  it('較舊回應不能覆蓋較新的詳情、次數及列表版本', async () => {
    const cache = client()
    cache.setQueryData<ThinkingPage>(['thinking', 'issues', {}], {
      content: [issue(1, 8), issue(1)], page: 0, size: 20, totalElements: 2, totalPages: 1,
    })
    let resolve!: (value: ThinkingIssue) => void
    api.get.mockReturnValueOnce(new Promise<ThinkingIssue>(done => { resolve = done }))
    const oldRequest = refreshThinking(cache, 7)
    await refreshThinking(cache, 7, issue(3))
    resolve(issue(2)); await oldRequest
    expect(cache.getQueryData<ThinkingIssue>(['thinking', 'issue', 7])?.recordCount).toBe(3)
    const rows = cache.getQueryData<ThinkingPage>(['thinking', 'issues', {}])!.content
    expect(rows.map(row => row.id)).toEqual([8, 7])
    expect(rows[1]?.rowVersion).toBe(3)
    expect(rows[1]?.latestPreview).toBe('版本 3')
  })
})
