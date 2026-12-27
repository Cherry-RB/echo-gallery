import { reactive } from 'vue'
import type { QueryClient } from '@tanstack/vue-query'
import { captureAuthSession } from './authSession'

interface ReturnContext {
  path: string
  scrollTop: number
  keywordDraft: string
  updated: boolean
}

const states = new WeakMap<QueryClient, {
  session: ReturnType<typeof captureAuthSession>
  showAllDomains: boolean
  collapsedDirections: Set<number>
  returning?: ReturnContext
}>()

export function thinkingListState(client: QueryClient) {
  let state = states.get(client)
  if (!state || !state.session()) {
    state = reactive({ session: captureAuthSession(), showAllDomains: false, collapsedDirections: new Set<number>() })
    states.set(client, state)
  }
  return state
}

export function markThinkingListUpdated(client: QueryClient) {
  const context = thinkingListState(client).returning
  if (context) context.updated = true
}
