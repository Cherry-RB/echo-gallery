import request from './request'
import type { MaterialLink } from '../../types/material'
import type {
  ThinkingDomain, ThinkingIssue, ThinkingContent, ThinkingCreate, ThinkingInfoPatch,
  ThinkingFilters, ThinkingPage, ThinkingMaterials, ThinkingWork,
} from '../../types/thinking'

const root = '/thinking'
const issuePath = (id: number) => root + '/issues/' + id
export const thinkingApi = {
  domains: () => request.get<never, ThinkingDomain[]>(root + '/domains'),
  saveDomain: (data: { name: string; description: string; desiredChange: string; themeColor: string; expectedVersion?: number }, id?: number) =>
    id == null ? request.post<never, ThinkingDomain>(root + '/domains', data)
      : request.patch<never, ThinkingDomain>(root + '/domains/' + id, data),
  deleteDomain: (id: number, expectedVersion: number) => request.delete(root + '/domains/' + id, { params: { expectedVersion } }),
  archiveDomain: (id: number, archived: boolean, expectedVersion: number) =>
    request.put<never, ThinkingDomain>(root + '/domains/' + id + '/archive', { archived, expectedVersion }),
  orderDomains: (domains: { id: number; expectedVersion: number }[]) =>
    request.put<never, ThinkingDomain[]>(root + '/domains/order', { domains }),
  list: (params: ThinkingFilters = {}) => request.get<never, ThinkingPage>(root + '/issues', { params }),
  get: (id: number) => request.get<never, ThinkingIssue>(issuePath(id)),
  create: (data: ThinkingCreate) => request.post<never, ThinkingIssue>(root + '/issues', data),
  info: (id: number, data: ThinkingInfoPatch) => request.patch<never, ThinkingIssue>(issuePath(id) + '/info', data),
  content: (id: number) => request.get<never, ThinkingContent>(issuePath(id) + '/content'),
  editContent: (id: number, section: 'history' | 'latest', text: string, expectedContentVersion: number) =>
    request.put<never, ThinkingContent>(issuePath(id) + '/content/' + section, { text, expectedContentVersion }),
  append: (id: number, data: { text: string; requestId: string; expectedContentVersion: number }) =>
    request.post<never, { requestId: string; replayed: boolean; issue: ThinkingIssue }>(issuePath(id) + '/records', data),
  counter: (id: number, value: number, expectedCounterVersion: number) =>
    request.put<never, ThinkingIssue>(issuePath(id) + '/counter', { value, expectedCounterVersion }),
  delete: (id: number, expectedRowVersion: number) =>
    request.delete(issuePath(id), { params: { expectedRowVersion } }),
  materials: (id: number) => request.get<never, ThinkingMaterials>(issuePath(id) + '/materials'),
  saveMaterial: (id: number, material: MaterialLink, expectedMaterialsVersion: number, materialId?: number) =>
    materialId == null
      ? request.post<never, ThinkingMaterials>(issuePath(id) + '/materials', { material, expectedMaterialsVersion })
      : request.put<never, ThinkingMaterials>(issuePath(id) + '/materials/' + materialId, { material, expectedMaterialsVersion }),
  deleteMaterial: (id: number, materialId: number, expectedMaterialsVersion: number) =>
    request.delete<never, ThinkingMaterials>(issuePath(id) + '/materials/' + materialId, { params: { expectedMaterialsVersion } }),
  works: (id: number) => request.get<never, ThinkingWork[]>(issuePath(id) + '/works'),
}
