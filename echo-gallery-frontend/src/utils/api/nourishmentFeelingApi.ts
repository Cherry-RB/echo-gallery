import type { NourishmentFeelingDto, NourishmentFeelingRequest } from '../../types/experimentTask'
import request from './request'

export const nourishmentFeelingApi = {
  list(archived: false | true | 'all' = false): Promise<NourishmentFeelingDto[]> {
    return request({ url: '/nourishment-feelings', method: 'GET', params: { archived } })
  },
  create(data: NourishmentFeelingRequest): Promise<NourishmentFeelingDto> {
    return request({ url: '/nourishment-feelings', method: 'POST', data })
  },
  update(id: number, data: NourishmentFeelingRequest): Promise<NourishmentFeelingDto> {
    return request({ url: `/nourishment-feelings/${id}`, method: 'PUT', data })
  },
  reorder(feelingIds: number[]): Promise<NourishmentFeelingDto[]> {
    return request({ url: '/nourishment-feelings/order', method: 'PUT', data: { feelingIds } })
  },
  setArchived(id: number, archived: boolean): Promise<NourishmentFeelingDto> {
    return request({ url: `/nourishment-feelings/${id}/${archived ? 'archive' : 'restore'}`, method: 'PUT' })
  },
}
