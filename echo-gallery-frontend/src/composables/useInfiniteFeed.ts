import { nextTick, onBeforeUnmount, onMounted, watch, type Ref } from 'vue'
import { useViewActive } from './useViewActive'

export function useInfiniteFeed(options: {
  trigger: Ref<HTMLElement | null>
  hasNextPage: Ref<boolean>
  fetching: Ref<boolean>
  error: Ref<unknown>
  count: Ref<number>
  fetchNextPage: () => Promise<unknown>
}) {
  const trigger = options.trigger
  const active = useViewActive()
  let observer: IntersectionObserver | undefined
  let resizeObserver: ResizeObserver | undefined
  let frame = 0
  let mounted = false
  let loading = false
  let stalled = false

  const loadMore = async (manual = false) => {
    if (!mounted || !active.value || loading || options.fetching.value || !options.hasNextPage.value) return
    if (!manual && (options.error.value || stalled)) return
    if (manual) stalled = false
    const previousCount = options.count.value
    loading = true
    try {
      await options.fetchNextPage()
      // 依畫面是否填滿決定續載；沒有新增資料時停止，避免空頁反覆請求。
      stalled = options.count.value <= previousCount
    } catch {
      // 查詢錯誤由使用端呈現，停止自動重試並保留手動載入入口。
      stalled = true
    } finally {
      loading = false
      scheduleCheck()
    }
  }
  const scheduleCheck = () => {
    if (!mounted) return
    void nextTick(() => {
      if (!mounted) return
      cancelAnimationFrame(frame)
      frame = requestAnimationFrame(() => {
        const bounds = trigger.value?.getBoundingClientRect()
        if (bounds && bounds.top <= window.innerHeight + 200 && bounds.bottom >= 0) void loadMore()
      })
    })
  }
  const onScroll = () => { scheduleCheck() }
  const onResize = () => { scheduleCheck() }
  const observe = (element: HTMLElement | null, previous?: HTMLElement | null) => {
    if (previous) observer?.unobserve(previous)
    resizeObserver?.disconnect()
    if (element) {
      observer?.observe(element)
      if (element.parentElement) resizeObserver?.observe(element.parentElement)
    }
    scheduleCheck()
  }
  watch(trigger, observe)
  watch([options.count, options.fetching, options.hasNextPage, active], () => {
    if (options.count.value === 0) stalled = false
    scheduleCheck()
  }, { flush: 'post' })
  onMounted(() => {
    mounted = true
    observer = new IntersectionObserver(scheduleCheck, { rootMargin: '200px' })
    resizeObserver = new ResizeObserver(scheduleCheck)
    observe(trigger.value)
    window.addEventListener('scroll', onScroll, { passive: true })
    window.addEventListener('resize', onResize)
  })
  onBeforeUnmount(() => {
    mounted = false
    cancelAnimationFrame(frame)
    observer?.disconnect()
    resizeObserver?.disconnect()
    window.removeEventListener('scroll', onScroll)
    window.removeEventListener('resize', onResize)
  })
  return { trigger, loadMore: () => loadMore(true) }
}
