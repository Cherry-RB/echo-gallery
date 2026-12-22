import request from './request'
import type { WorkDetail, WorkInfo, WorkPage, WorkSource, WorkSourceInput, WorkSources, WorkSummary, WorkUsage, ExperimentOption, WorkSection } from '../../types/work'
import type { MaterialLink } from '../../types/material'
import type { TreasureContent } from '../../types/treasure'
const root = '/creative-works'
export const workApi = {
  list: (params: Record<string, unknown> = {}) => request.get<never, WorkPage<WorkSummary>>(root, { params }),
  detail: (id: number) => request.get<never, WorkDetail>(`${root}/${id}`),
  fromTreasure: (id: number) => request.get<never, WorkSummary[]>(`${root}/treasure/${id}`),
  treasureCandidates: (id: number, params: Record<string, unknown> = {}) => request.get<never, WorkPage<WorkSummary>>(`${root}/treasure/${id}/candidates`, { params }),
  replaceTreasureWorks: (id: number, workIds: number[], expectedWorkIds: number[]) => request.put<never, WorkSummary[]>(`${root}/treasure/${id}/works`, { workIds, expectedWorkIds }),
  experiments: () => request.get<never, ExperimentOption[]>(`${root}/experiments`),
  create: (data: WorkInfo & { sources?: WorkSourceInput[] }) => request.post<never, WorkDetail>(root, data),
  info: (id: number, data: WorkInfo) => request.put<never, WorkDetail>(`${root}/${id}`, data),
  body: (id: number, body: string, expectedVersion: number) => request.put<never, { body: string; bodyVersion: number; editedAt: string }>(`${root}/${id}/body`, { body, expectedVersion }),
  section: (id: number, section: WorkSection, body: string, expectedVersion: number) => request.put<never, { body: string; bodyVersion: number; editedAt: string }>(`${root}/${id}/sections/${section}`, { body, expectedVersion }),
  update: (id: number, section: string, data?: unknown) => request.put<never, WorkDetail>(`${root}/${id}/${section}`, data),
  delete: (id: number) => request.delete(`${root}/${id}`),
  sources: (id: number) => request.get<never, WorkSources>(`${root}/${id}/sources`),
  addSources: (id: number, sources: WorkSourceInput[], expectedVersion: number) => request.post<never, WorkSources>(`${root}/${id}/sources`, { sources, expectedVersion }),
  removeSource: (id: number, sourceId: number, expectedVersion: number) => request.delete<never, WorkSources>(`${root}/${id}/sources/${sourceId}`, { params: { expectedVersion } }),
  updateMaterial: (id: number, sourceId: number, material: MaterialLink, expectedVersion: number) => request.put<never, WorkSources>(`${root}/${id}/sources/${sourceId}`, { material, expectedVersion }),
  candidates: (params: Record<string, unknown>) => request.get<never, WorkPage<WorkSource>>(`${root}/candidates`, { params }),
  usages: (recordIds: number[]) => request.get<never, WorkUsage[]>(`${root}/usages`, { params: { recordIds: recordIds.join(',') } }),
  createTreasure: (id: number, data: TreasureContent) => request.post<never, WorkDetail>(`${root}/${id}/treasure`, data),
  unlink: (id: number) => request.delete<never, WorkDetail>(`${root}/${id}/treasure`),
}
