import { describe, expect, it } from 'vitest'
import { fitDomainRow } from './domainRow'

describe('領域列寬度分配', () => {
  it('超過四個領域仍可全部顯示，剛好放下時不預留展開按鈕', () => {
    expect(fitDomainRow(580, [80, 60, 60], [60, 60, 60, 60, 60], 120, 10))
      .toEqual({ overflow: false, indices: [0, 1, 2, 3, 4] })
  })
  it('依名稱寬度、固定入口與按鈕所需空間收合', () => {
    expect(fitDomainRow(450, [80, 60, 60], [60, 120, 60], 120, 10))
      .toEqual({ overflow: true, indices: [0] })
  })
  it('收合時保留排在後方的選中領域，順序不變', () => {
    expect(fitDomainRow(510, [80, 60, 60], [60, 60, 60, 60, 60], 120, 10, 4))
      .toEqual({ overflow: true, indices: [0, 4] })
  })
  it('沒有領域或窄到固定入口也放不下時仍可安全計算', () => {
    expect(fitDomainRow(100, [80, 60, 60], [], 120, 10)).toEqual({ overflow: false, indices: [] })
    expect(fitDomainRow(200, [80, 60, 60], [100, 100], 120, 10, 1))
      .toEqual({ overflow: true, indices: [1] })
  })
})
