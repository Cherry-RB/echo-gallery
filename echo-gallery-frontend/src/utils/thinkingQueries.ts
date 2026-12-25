import type { QueryClient } from '@tanstack/vue-query'
import type { ThinkingContent, ThinkingIssue, ThinkingMaterials, ThinkingPage, ThinkingSavedParts } from '../types/thinking'
import { thinkingApi } from './api/thinkingApi'
import { captureAuthSession, type AuthSessionGuard } from './authSession'

export async function removeThinkingIssueQueries(client: QueryClient, id: number, session: AuthSessionGuard) {
  if (!session()) return
  // 刪除後先停止並移除單筆查詢，避免刷新集合時重新讀取已不存在的議題。
  const filters = { predicate: (query: { queryKey: readonly unknown[] }) =>
    query.queryKey[0] === 'thinking' && query.queryKey[2] === id &&
    ['issue', 'content', 'materials', 'works'].includes(String(query.queryKey[1])) }
  await client.cancelQueries(filters)
  if (session()) client.removeQueries(filters)
}

async function cancelThinkingQueries(client: QueryClient, id: number) {
  // 查詢完成時會直接寫入快取，必須先取消，才能讓下方的版本檢查生效。
  await Promise.all([
    client.cancelQueries({ queryKey: ['thinking', 'issue', id], exact: true }),
    client.cancelQueries({ queryKey: ['thinking', 'issues'] }),
    client.cancelQueries({ queryKey: ['thinking', 'content', id], exact: true }),
    client.cancelQueries({ queryKey: ['thinking', 'materials', id], exact: true }),
  ])
}

async function invalidateThinkingLists(client: QueryClient, session: AuthSessionGuard) {
  if (!session()) return
  await client.invalidateQueries({ queryKey: ['thinking', 'issues'], refetchType: 'none' })
  if (!session()) return
  // 首次載入被取消時沒有可回填的資料，必須恢復活躍查詢；已顯示的列表保持原排列。
  await client.refetchQueries({
    queryKey: ['thinking', 'issues'],
    type: 'active',
    predicate: query => query.state.data === undefined && query.state.status === 'pending',
  }, { cancelRefetch: false })
}

function mergeIssue(previous: ThinkingIssue | undefined, incoming: ThinkingIssue): ThinkingIssue {
  if (!previous) return incoming
  const latest = previous.rowVersion > incoming.rowVersion ? previous : incoming
  // 整體版本可能由區段回應推高，其他欄位仍須依各自版本合併。
  const info = previous.infoVersion > incoming.infoVersion ? previous : incoming
  const content = previous.contentVersion > incoming.contentVersion ? previous : incoming
  const counter = previous.counterVersion > incoming.counterVersion ? previous : incoming
  return {
    ...latest,
    title: info.title, description: info.description, currentFocus: info.currentFocus, nextStep: info.nextStep,
    conclusion: info.conclusion, status: info.status, domain: info.domain, infoVersion: info.infoVersion,
    ...contentFields(content),
    recordCount: counter.recordCount, counterVersion: counter.counterVersion,
    materialsVersion: Math.max(previous.materialsVersion, incoming.materialsVersion),
  }
}

function contentFields(value: ThinkingIssue) {
  return {
    contentVersion: value.contentVersion, hasHistory: value.hasHistory, latestText: value.latestText,
    latestPreview: value.latestPreview, latestCreatedAt: value.latestCreatedAt, latestEditedAt: value.latestEditedAt,
  }
}

export async function publishThinkingParts(client: QueryClient, id: number, parts: ThinkingSavedParts, session: AuthSessionGuard) {
  if (!session()) return false
  await cancelThinkingQueries(client, id)
  if (!session()) return false
  const incomingContent = parts.content, incomingMaterials = parts.materials
  const content = incomingContent
    ? client.setQueryData<ThinkingContent>(['thinking', 'content', id], previous =>
      previous && previous.contentVersion > incomingContent.contentVersion ? previous : incomingContent) : undefined
  const materials = incomingMaterials
    ? client.setQueryData<ThinkingMaterials>(['thinking', 'materials', id], previous =>
      previous && previous.version > incomingMaterials.version ? previous : incomingMaterials) : undefined
  const characters = Array.from(content?.latestText ?? '')
  const patch = (previous: ThinkingIssue): ThinkingIssue => {
    return {
      ...previous,
      ...(content && content.contentVersion >= previous.contentVersion ? {
        contentVersion: content.contentVersion, rowVersion: Math.max(previous.rowVersion, content.rowVersion),
        hasHistory: content.historyText.length > 0, latestText: content.latestText,
        latestPreview: characters.slice(0, 600).join('') + (characters.length > 600 ? '…' : ''),
        latestCreatedAt: content.latestCreatedAt, latestEditedAt: content.latestEditedAt,
      } : {}),
      materialsVersion: Math.max(previous.materialsVersion, materials?.version ?? previous.materialsVersion),
    }
  }
  client.setQueryData<ThinkingIssue>(['thinking', 'issue', id], previous => previous ? patch(previous) : previous)
  client.setQueriesData<ThinkingPage>({ queryKey: ['thinking', 'issues'] }, previous => previous
    ? { ...previous, content: previous.content.map(item => item.id === id ? patch(item) : item) } : previous)
  // 即使後續讀取失敗，已保存的區段仍可閱讀；其他資訊標為待重新核對。
  await Promise.all([
    client.invalidateQueries({ queryKey: ['thinking', 'issue', id], exact: true, refetchType: 'none' }),
    invalidateThinkingLists(client, session),
    client.invalidateQueries({ queryKey: ['overview'], refetchType: 'none' }),
  ])
  return session()
}

export async function refreshThinking(client: QueryClient, id: number, saved?: ThinkingIssue, session: AuthSessionGuard = captureAuthSession()) {
  if (!session()) return
  const issue = saved ?? await thinkingApi.get(id)
  if (!session()) return
  await cancelThinkingQueries(client, id)
  if (!session()) return
  const current = client.setQueryData<ThinkingIssue>(['thinking', 'issue', id], previous => mergeIssue(previous, issue))!
  client.setQueriesData<ThinkingPage>({ queryKey: ['thinking', 'issues'] }, previous => previous
    ? { ...previous, content: previous.content.map(item => item.id === id ? mergeIssue(item, current) : item) } : previous)
  const content = client.getQueryData<ThinkingContent>(['thinking', 'content', id])
  const materials = client.getQueryData<ThinkingMaterials>(['thinking', 'materials', id])
  await Promise.all([
    invalidateThinkingLists(client, session),
    ...(!content || content.contentVersion < current.contentVersion
      ? [client.invalidateQueries({ queryKey: ['thinking', 'content', id] })] : []),
    ...(!materials || materials.version < current.materialsVersion
      ? [client.invalidateQueries({ queryKey: ['thinking', 'materials', id] })] : []),
    client.invalidateQueries({ queryKey: ['overview'] }),
  ])
  return current
}
