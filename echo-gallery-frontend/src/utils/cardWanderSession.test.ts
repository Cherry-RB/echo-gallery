import { beforeEach, describe, expect, it } from 'vitest'
import {
  appendRandomCard,
  createCardWanderSession,
  readCardWanderSession,
  writeCardWanderSession,
} from './cardWanderSession'

const page = (ids: string[]) => ({
  content: ids.map(id => ({ id }) as never),
  nextCursor: 'next-page',
  hasMore: true,
  fingerprint: 'round-a',
  total: 3,
})

describe('card wander session', () => {
  beforeEach(() => sessionStorage.clear())

  it('保留漫遊範圍、游標與卡片順序', () => {
    const session = createCardWanderSession(page(['9', '8']), 'theme', 'seed-a', 12)
    writeCardWanderSession('session-a', session)

    expect(readCardWanderSession('session-a')).toEqual({
      scope: 'theme', themeBoardId: 12, seed: 'seed-a', nextCursor: 'next-page', hasMore: true, cardIds: ['9'], currentIndex: 0,
    })
  })

  it('依後端不重複序列保留完整瀏覽歷程', () => {
    const initial = createCardWanderSession(page(['9']), 'all', 'seed-a')
    expect(appendRandomCard(initial, { id: '8' } as never, { ...page(['8']), hasMore: false, nextCursor: '' })).toMatchObject({ cardIds: ['9', '8'], hasMore: false, nextCursor: '' })
  })
})
