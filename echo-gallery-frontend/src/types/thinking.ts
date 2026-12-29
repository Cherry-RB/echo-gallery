import type { PageResponse } from './common'
import type { MaterialLink } from './material'

export type ThinkingStatus = 'INCUBATING' | 'THINKING' | 'TRYING' | 'PAUSED' | 'CONCLUDED'
export const thinkingStatuses: Record<ThinkingStatus, string> = {
  INCUBATING: '醞釀中', THINKING: '思考中', TRYING: '嘗試中', PAUSED: '暫放', CONCLUDED: '已收束',
}
export interface ThinkingDomain {
  id: number; name: string; description: string; desiredChange: string; themeColor: string
  version: number; createdAt: string; updatedAt: string; archived: boolean; displayOrder: number
}
export interface ThinkingIssue {
  id: number; title: string; description: string; currentFocus: string; nextStep: string; conclusion: string
  status: ThinkingStatus; domain: { id: number; name: string } | null
  latestPreview: string; latestText?: string | null; latestCreatedAt: string | null; latestEditedAt: string | null; hasHistory: boolean
  recordCount: number; infoVersion: number; contentVersion: number; counterVersion: number
  materialsVersion: number; rowVersion: number; createdAt: string; updatedAt: string
}
export interface ThinkingContent {
  historyText: string; latestText: string | null; latestCreatedAt: string | null
  latestEditedAt: string | null; contentVersion: number; rowVersion: number
}
export interface ThinkingMaterial extends MaterialLink { id: number; createdAt: string; updatedAt: string }
export interface ThinkingMaterials { version: number; items: ThinkingMaterial[] }
export interface ThinkingSavedParts { content?: ThinkingContent; materials?: ThinkingMaterials }
export interface ThinkingWork { workId: number; title: string; archived: boolean }
export interface ThinkingFilters {
  keyword?: string; domainId?: number; unclassified?: boolean; archivedDomains?: boolean; status?: ThinkingStatus | 'ALL' | 'ACTIVE'
  sort?: 'updated' | 'created' | 'latest'; page?: number; size?: number
}
export interface ThinkingCreate {
  title: string; domainId: number | null; description: string; requestId: string
}
export interface ThinkingInfoPatch {
  expectedInfoVersion: number; title?: string; description?: string; currentFocus?: string
  nextStep?: string; conclusion?: string; domainId?: number | null; status?: ThinkingStatus
}
export type ThinkingPage = PageResponse<ThinkingIssue>
export type ThinkingEditMode = 'create' | 'info' | 'description' | 'thinkingNow'
  | 'conclusion' | 'history' | 'latest' | 'counter' | 'material'
