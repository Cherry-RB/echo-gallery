import { beforeEach, describe, expect, it } from 'vitest'
import {
  appendRandomCard,
  createCardWanderSession,
  readCardWanderSession,
  writeCardWanderSession,
} from './cardWanderSession'

const page = (ids: string[]) => ({
  content: ids.map(id => ({ id }) as never),
  startId: 9,
  cursorId: 3,
  hasMore: true,
})

describe('card wander session', () => {
  beforeEach(() => sessionStorage.clear())

  it('保留漫遊範圍、游標與卡片順序', () => {
    const session = createCardWanderSession(page(['9', '8']), 'theme', 12)
    writeCardWanderSession('session-a', session)

    expect(readCardWanderSession('session-a')).toEqual({
      scope: 'theme', themeBoardId: 12, cardIds: ['9'], currentIndex: 0,
    })
  })

  it('允許再次抽到同一張卡片，保留完整瀏覽歷程', () => {
    const initial = createCardWanderSession(page(['9']), 'all')
    expect(appendRandomCard(initial, { id: '9' } as never)).toMatchObject({ cardIds: ['9', '9'] })
  })
})
