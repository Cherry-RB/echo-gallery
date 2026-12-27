import { mount, flushPromises } from '@vue/test-utils'
import { defineComponent, h, ref } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useInfiniteFeed } from './useInfiniteFeed'

const wrappers: ReturnType<typeof mount>[] = []
beforeEach(() => {
  vi.useFakeTimers()
  vi.stubGlobal('requestAnimationFrame', (callback: FrameRequestCallback) => setTimeout(() => callback(0), 1))
  vi.stubGlobal('cancelAnimationFrame', clearTimeout)
  vi.stubGlobal('IntersectionObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.stubGlobal('ResizeObserver', class { observe() {} disconnect() {} })
})
afterEach(() => {
  wrappers.splice(0).forEach(wrapper => wrapper.unmount())
  vi.useRealTimers()
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

function renderFeed(options: { initialFetching?: boolean; fail?: boolean; offscreenAfter?: number } = {}) {
  const fetching = ref(options.initialFetching ?? false), hasNextPage = ref(true), error = ref<unknown>(null), count = ref(15)
  let attempts = 0
  const fetchNextPage = vi.fn(async () => {
    fetching.value = true
    attempts++
    await Promise.resolve()
    if (options.fail) error.value = new Error('網路中斷')
    else { error.value = null; count.value += 15 }
    fetching.value = false
  })
  let manual!: () => Promise<void>
  const wrapper = mount(defineComponent({ setup() {
    const trigger = ref<HTMLElement | null>(null)
    const feed = useInfiniteFeed({ trigger, fetching, hasNextPage, error, count, fetchNextPage })
    manual = feed.loadMore
    return () => h('div', { ref: trigger })
  } }))
  vi.spyOn(wrapper.element, 'getBoundingClientRect').mockImplementation(() => ({
    top: attempts >= (options.offscreenAfter ?? Infinity) ? 2000 : 100,
    bottom: attempts >= (options.offscreenAfter ?? Infinity) ? 2001 : 101,
  } as DOMRect))
  wrappers.push(wrapper)
  return { fetching, hasNextPage, error, fetchNextPage, manual }
}

describe('收藏列表自動補載', () => {
  it('初始請求完成後，底部一直可見仍會依序補載，直到離開預載範圍', async () => {
    const feed = renderFeed({ initialFetching: true, offscreenAfter: 3 })
    await vi.advanceTimersByTimeAsync(10)
    expect(feed.fetchNextPage).not.toHaveBeenCalled()
    feed.fetching.value = false
    await vi.advanceTimersByTimeAsync(20)
    expect(feed.fetchNextPage).toHaveBeenCalledTimes(3)
  })

  it('單次最多自動補載五頁，仍可手動繼續；無下一頁時停止', async () => {
    const feed = renderFeed()
    await vi.advanceTimersByTimeAsync(30)
    expect(feed.fetchNextPage).toHaveBeenCalledTimes(5)
    feed.hasNextPage.value = false
    await feed.manual()
    expect(feed.fetchNextPage).toHaveBeenCalledTimes(5)
    feed.hasNextPage.value = true
    await feed.manual()
    expect(feed.fetchNextPage).toHaveBeenCalledTimes(6)
  })

  it('失敗後不持續自動重試，使用者仍可重試', async () => {
    const feed = renderFeed({ fail: true })
    await vi.advanceTimersByTimeAsync(20)
    expect(feed.fetchNextPage).toHaveBeenCalledTimes(1)
    await feed.manual()
    expect(feed.fetchNextPage).toHaveBeenCalledTimes(2)
  })

  it('離開頁面後取消排程，不再載入', async () => {
    const feed = renderFeed()
    wrappers.pop()!.unmount()
    await flushPromises()
    await vi.advanceTimersByTimeAsync(20)
    expect(feed.fetchNextPage).not.toHaveBeenCalled()
  })
})
