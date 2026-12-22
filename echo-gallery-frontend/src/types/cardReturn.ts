export interface CardReturnOverviewResponse {
  state: {
    todayReturnPoolCount: number
    recurringCardCount: number
    pausedCardCount: number
    archivedCardCount: number
    needsProcessingCardCount: number
    neverReviewedCardCount: number
    scheduleIssueCardCount: number
  }
  cadenceBands: Array<{ key: string; cardCount: number }>
  forecastDays: Array<{ date: string; cardCount: number }>
  snoozeBands: Array<{ key: string; cardCount: number }>
}
