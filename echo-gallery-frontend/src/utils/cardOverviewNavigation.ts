import type { LocationQuery } from 'vue-router'
import type { CardSearchParams } from '../types/card'

export const cardSearchLocation = (filters: CardSearchParams) => ({
  path: '/search',
  query: Object.fromEntries(Object.entries(filters).filter(([, value]) => value !== undefined)
    .map(([key, value]) => [key, String(value)])),
})

type OverviewFilters = Pick<CardSearchParams, 'archiveStatus' | 'recurrenceStatus' | 'minIntervalDays' | 'maxIntervalDays'
  | 'minSnoozeCount' | 'maxSnoozeCount' | 'needsProcessing' | 'neverReviewed' | 'scheduleIssue' | 'todayReturnPool' | 'forecastDate'>

export function cardOverviewFilters(query: LocationQuery): OverviewFilters {
  const filters: OverviewFilters = {}
  if (['ACTIVE', 'ARCHIVED', 'ALL'].includes(String(query.archiveStatus))) filters.archiveStatus = query.archiveStatus as CardSearchParams['archiveStatus']
  if (['ACTIVE', 'PAUSED', 'ALL'].includes(String(query.recurrenceStatus))) filters.recurrenceStatus = query.recurrenceStatus as CardSearchParams['recurrenceStatus']
  for (const key of ['minIntervalDays', 'maxIntervalDays', 'minSnoozeCount', 'maxSnoozeCount'] as const) {
    const value = String(query[key] ?? '')
    const number = Number(value)
    if (/^\d+$/.test(value) && Number.isSafeInteger(number) && number >= (key.includes('Interval') ? 1 : 0)
      && number <= (key.includes('Interval') ? 365 : 2147483647)) filters[key] = number
  }
  for (const key of ['needsProcessing', 'neverReviewed', 'scheduleIssue', 'todayReturnPool'] as const) {
    if (query[key] === 'true') filters[key] = true
  }
  const date = String(query.forecastDate ?? '')
  if (/^\d{4}-\d{2}-\d{2}$/.test(date) && !Number.isNaN(Date.parse(date))
    && new Date(date).toISOString().slice(0, 10) === date) filters.forecastDate = date
  return filters
}

export function overviewFilterLabels(filters: CardSearchParams) {
  const labels: string[] = []
  if (filters.minSnoozeCount !== undefined || filters.maxSnoozeCount !== undefined) {
    labels.push(`連續延後：${filters.minSnoozeCount ?? 0}${filters.maxSnoozeCount === undefined ? ' 次以上' : `～${filters.maxSnoozeCount} 次`}`)
  }
  if (filters.neverReviewed) labels.push('尚無回顧紀錄')
  if (filters.scheduleIssue) labels.push('排程需檢查：週期與預定日期其中一項缺漏')
  if (filters.todayReturnPool) labels.push('今日回流範圍（含今日已提供及符合回流條件的卡片）')
  if (filters.forecastDate) labels.push(`預定回流日期：${filters.forecastDate}`)
  return labels
}
