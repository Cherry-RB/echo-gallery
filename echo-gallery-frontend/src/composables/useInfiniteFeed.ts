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
  let autoLoads = 0

  const loadMore = async (manual = false) => {
    if (!mounted || !active.value || options.fetching.value || !options.hasNextPage.value) return
    if (!manual && (options.error.value || autoLoads >= 5)) return
    if (manual) autoLoads = 0
    autoLoads++
    await options.fetchNextPage()
    scheduleCheck()
  }
  const scheduleCheck = () => {
    if (!mounted) return
    cancelAnimationFrame(frame)
    void nextTick(() => {
      if (!mounted) return
      frame = requestAnimationFrame(() => {
        const bounds = trigger.value?.getBoundingClientRect()
        if (bounds && bounds.top <= window.innerHeight + 200 && bounds.bottom >= 0) void loadMore()
      })
    })
  }
  const onScroll = () => { autoLoads = 0; scheduleCheck() }
  const onResize = () => { autoLoads = 0; scheduleCheck() }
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
    if (options.count.value === 0) autoLoads = 0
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
