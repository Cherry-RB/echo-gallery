import { shallowRef } from 'vue'

export interface WorkUseTarget {
  cardIds?: number[]
  cardTitle?: string
  recordIds?: number[]
  recordTitle?: string
  experimentId?: number
  returnToHistory?: boolean
}

export const workUseTarget = shallowRef<WorkUseTarget>()
