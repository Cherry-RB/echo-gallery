import type { TreasureEvent, TreasureGrowth, TreasureSummary } from './treasure'

export type OverviewPeriodDays = 7 | 30 | 90

export interface OverviewResponse {
  periodDays: OverviewPeriodDays
  periodStartAt: string
  periodEndAt: string
  current: {
    activeExperimentCount: number
    treasureCount: number
    workCount: number
    experimentTries: OverviewExperimentTry[]
    treasureActions: TreasureSummary[]
  }
  period: {
    treasureGrowth: TreasureGrowth
    recentTreasureYields: TreasureEvent[]
    recentTreasureProgress: TreasureEvent[]
    activities: OverviewActivity[]
    recentExperimentMaterials: OverviewExperimentMaterial[]
  }
}

export interface OverviewActivity {
  key: 'experiment-material' | 'exploration-record' | 'treasure-collected' | 'treasure-promoted' | 'treasure-yield'
  value: number
}

export interface OverviewExperimentMaterial {
  id: number; recordId: number; url: string; label: string | null; note: string | null; addedAt: string; experimentId: number; experimentTitle: string
}

export interface OverviewRecentResponse {
  periodDays: OverviewPeriodDays
  periodStartAt: string
  periodEndAt: string
  period: OverviewResponse['period']
}

export interface OverviewExperimentTry {
  experimentId: number
  experimentTitle: string
  summary: string
  explorationRecordCount: number
}
