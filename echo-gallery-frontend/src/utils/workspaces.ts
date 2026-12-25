export type Workspace = 'collection' | 'studio' | 'common'

export const workspaceEntries = { collection: '/board/today', studio: '/overview' } as const

export function workspaceForPath(path: string): Workspace {
  if (/^\/(?:card(?:\/|$)|board\/(?!goals)|search(?:\/|$)|center\/tag(?:\/|$)|overview\/cards(?:\/|$))/.test(path)) return 'collection'
  if (/^\/(?:overview|thinking|experiments|works|treasures)(?:\/|$)/.test(path)) return 'studio'
  return 'common'
}

export function safeEntry(target: unknown, isKnownRoute: (path: string) => boolean): string {
  const fallback = workspaceEntries.collection
  if (typeof target !== 'string' || !target.startsWith('/') || target.startsWith('//') || /[\\\u0000-\u0020]/.test(target)) return fallback
  try {
    const url = new URL(target, 'https://echo-gallery.local')
    if (url.origin !== 'https://echo-gallery.local'
      || /^\/(?:login|register|logout|goals|issues|board\/goals)(?:\/|$)/i.test(url.pathname)
      || !isKnownRoute(url.pathname)) return fallback
    return `${url.pathname}${url.search}${url.hash}`
  } catch {
    return fallback
  }
}
