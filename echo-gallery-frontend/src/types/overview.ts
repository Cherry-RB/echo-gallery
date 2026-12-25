import type { TreasureEvent, TreasureGrowth, TreasureSummary } from './treasure'
import type { ThinkingIssue } from './thinking'

export type OverviewPeriodDays = 7 | 30 | 90
export interface OverviewResponse {
  periodDays: OverviewPeriodDays
  periodStartAt: string
  periodEndAt: string
  current: {
    activeIssueCount: number; treasureCount: number; workCount: number
    thinkingIssues: ThinkingIssue[]; treasureActions: TreasureSummary[]
  }
  period: {
    treasureGrowth: TreasureGrowth; recentTreasureYields: TreasureEvent[]; recentTreasureProgress: TreasureEvent[]
    activities: OverviewActivity[]; recentThinkingMaterials: OverviewThinkingMaterial[]
  }
}
export interface OverviewActivity {
  key: 'thinking-material' | 'thinking-record' | 'treasure-collected' | 'treasure-promoted' | 'treasure-yield'
  value: number
}
export interface OverviewThinkingMaterial {
  id: number; issueId: number; url: string; label: string | null; note: string | null; addedAt: string; issueTitle: string
}
export interface OverviewRecentResponse {
  periodDays: OverviewPeriodDays; periodStartAt: string; periodEndAt: string; period: OverviewResponse['period']
}
export type OverviewThinkingIssue = ThinkingIssue
