import { shallowRef } from 'vue'

export interface WorkUseTarget {
  issueIds?: number[]
  issueTitle?: string
  domainId?: number
  returnToHistory?: boolean
}

export const workUseTarget = shallowRef<WorkUseTarget>()
