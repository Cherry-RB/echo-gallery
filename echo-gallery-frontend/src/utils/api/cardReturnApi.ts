import request from './request'
import type { CardReturnOverviewResponse } from '../../types/cardReturn'
export const cardReturnApi = {
  get: (): Promise<CardReturnOverviewResponse> => request({ url: '/overview/card-return', method: 'GET' }),
}
