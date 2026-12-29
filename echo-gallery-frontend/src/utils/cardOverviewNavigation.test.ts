import { describe, expect, it } from 'vitest'
import { cardOverviewFilters, cardSearchLocation, overviewFilterLabels } from './cardOverviewNavigation'

describe('收藏統計明細條件', () => {
  it('延後範圍可從入口還原，包含未封存但已暫停的卡片', () => {
    const location = cardSearchLocation({ archiveStatus: 'ACTIVE', minSnoozeCount: 3, maxSnoozeCount: 5 })
    const filters = cardOverviewFilters(location.query)
    expect(filters).toEqual({ archiveStatus: 'ACTIVE', minSnoozeCount: 3, maxSnoozeCount: 5 })
    expect(overviewFilterLabels(filters)).toEqual(['連續延後：3～5 次'])
  })
  it('忽略非法日期、負數、溢位和未知狀態', () => {
    expect(cardOverviewFilters({ forecastDate: '2026-02-30', minSnoozeCount: '-1', maxSnoozeCount: '9999999999999',
      minIntervalDays: '366', recurrenceStatus: 'unknown' })).toEqual({})
  })
  it('保留日期與排程檢查等條件，顯示條件名稱', () => {
    const filters = cardOverviewFilters({ forecastDate: '2026-12-30', neverReviewed: 'true', scheduleIssue: 'true', todayReturnPool: 'true' })
    expect(filters.forecastDate).toBe('2026-12-30')
    expect(overviewFilterLabels(filters)).toHaveLength(4)
  })
})
