import type {
  ExperimentTaskCreateRequest,
  ExperimentTaskDto,
  ExperimentTaskOutcome,
  ExperimentTaskPage,
  ExperimentTaskStatus,
  ExperimentTaskUpdateRequest,
} from '../../types/experimentTask'
import type { ExperimentRecordDto } from '../../types/experiment'
import type { PageResponse } from '../../types/card'
import request from './request'

type TaskFilters = {
  experimentId?: number
  feelingId?: number
  status?: ExperimentTaskStatus | 'ALL'
  page?: number
  size?: number
}

export const experimentTaskApi = {
  list(filters: TaskFilters = {}): Promise<ExperimentTaskPage> {
    return request({ url: '/experiment-tasks', method: 'GET', params: filters })
  },
  listByExperiment(experimentId: number, filters: Omit<TaskFilters, 'experimentId'> = {}): Promise<ExperimentTaskPage> {
    return request({ url: `/experiments/${experimentId}/tasks`, method: 'GET', params: filters })
  },
  create(data: ExperimentTaskCreateRequest): Promise<ExperimentTaskDto> {
    return request({ url: '/experiment-tasks', method: 'POST', data })
  },
  update(id: number, data: ExperimentTaskUpdateRequest): Promise<ExperimentTaskDto> {
    return request({ url: `/experiment-tasks/${id}`, method: 'PUT', data })
  },
  setStatus(id: number, status: ExperimentTaskStatus, expectedVersion: number): Promise<ExperimentTaskDto> {
    return request({ url: `/experiment-tasks/${id}/status`, method: 'PUT', data: { status, expectedVersion } })
  },
  delete(id: number): Promise<void> {
    return request({ url: `/experiment-tasks/${id}`, method: 'DELETE' })
  },
  feedback(id: number, outcome: ExperimentTaskOutcome, previousOutcome?: ExperimentTaskOutcome, expectedVersion?: number): Promise<ExperimentTaskDto> {
    return request({ url: `/experiment-tasks/${id}/feedback`, method: 'POST', data: { outcome, previousOutcome, expectedVersion } })
  },
  undoFeedback(id: number, outcome: ExperimentTaskOutcome, expectedVersion: number): Promise<ExperimentTaskDto> {
    return request({ url: `/experiment-tasks/${id}/feedback/undo`, method: 'POST', data: { outcome, expectedVersion } })
  },
  listLinkedRecords(id: number, page = 0, size = 3): Promise<PageResponse<ExperimentRecordDto>> {
    return request({ url: `/experiment-tasks/${id}/records`, method: 'GET', params: { page, size } })
  },
}
