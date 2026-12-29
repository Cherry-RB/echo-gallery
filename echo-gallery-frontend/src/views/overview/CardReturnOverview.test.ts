import { mount, flushPromises } from '@vue/test-utils'
import { createMemoryHistory, createRouter, RouterView } from 'vue-router'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import CardReturnOverview from './CardReturnOverview.vue'
import type { CardReturnOverviewResponse } from '../../types/cardReturn'

const api = vi.hoisted(() => ({ get: vi.fn() }))
vi.mock('../../utils/api/cardReturnApi', () => ({ cardReturnApi: api }))
const wrappers: ReturnType<typeof mount>[] = [], clients: QueryClient[] = []
const fixture = (): CardReturnOverviewResponse => ({
  state: { todayReturnPoolCount: 2, recurringCardCount: 3, pausedCardCount: 1, archivedCardCount: 4,
    needsProcessingCardCount: 1, neverReviewedCardCount: 2, scheduleIssueCardCount: 1 },
  cadenceBands: [
    { key: '1-7', cardCount: 3 }, { key: '8-14', cardCount: 0 }, { key: '15-30', cardCount: 2 },
    { key: '31-60', cardCount: 0 }, { key: '61-90', cardCount: 1 }, { key: '91-180', cardCount: 0 }, { key: '181+', cardCount: 1 },
  ],
  forecastDays: Array.from({ length: 7 }, (_, index) => ({ date: new Date(Date.UTC(2026, 11, 27 + index)).toISOString().slice(0, 10),
    cardCount: index === 0 ? 2 : 0 })),
  snoozeBands: [{ key: '3-5', cardCount: 1 }, { key: '6-10', cardCount: 0 }, { key: '11+', cardCount: 2 }],
})

beforeEach(() => vi.clearAllMocks())
afterEach(() => {
  wrappers.splice(0).forEach(w => w.unmount())
  clients.splice(0).forEach(c => c.clear())
})

async function render(snapshot = fixture()) {
  api.get.mockResolvedValue(snapshot)
  const router = createRouter({ history: createMemoryHistory(), routes: [
    { path: '/overview/cards', component: CardReturnOverview },
    { path: '/search', component: { template: '<div class="search-destination" />' } },
  ] })
  await router.push('/overview/cards')
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } }); clients.push(client)
  const wrapper = mount(RouterView, { attachTo: document.body, global: {
    plugins: [router, [VueQueryPlugin, { queryClient: client }]],
    stubs: { 'el-button': true, 'el-result': true },
  } })
  wrappers.push(wrapper)
  await flushPromises()
  return { wrapper, router }
}

const labels = ['今日回流', '回流中', '暫停中', '已封存', '待整理', '從未回顧', '排程需留意']

describe('回流狀態的原版布局與明細互動', () => {
  it('保留七個指標與三個延後區間，數字和名稱在同一連結內，不增加重複入口', async () => {
    const { wrapper } = await render()
    expect(wrapper.findAll('.state-item')).toHaveLength(7)
    expect(wrapper.findAll('.state-item .metric-label').map(item => item.text())).toEqual(labels)
    expect(wrapper.findAll('.snooze-item')).toHaveLength(3)
    expect(wrapper.find('.state-group').exists()).toBe(false)
    expect(wrapper.find('details').exists()).toBe(false)
    expect(wrapper.get('#card-return-state-title').text()).toBe('館藏卡片的此刻光景')
    expect(wrapper.get('#card-return-snooze-title').text()).toBe('一再留待下回的收藏')
    expect(wrapper.get('#card-return-forecast-title').text()).toBe('即將重逢 · 2 張')
    expect(wrapper.text()).not.toContain('除已封存外')
    expect(wrapper.find('.state-panel button').exists()).toBe(false)
    expect(wrapper.findAll('a').some(link => link.text() === '查看卡片')).toBe(false)
    const item = wrapper.get('a.state-item')
    expect(item.find('.metric-value').exists()).toBe(true)
    expect(item.find('.metric-unit').text()).toBe('張')
    expect(item.find('.metric-label').text()).toBe('今日回流')
  })

  it('七個指標各自套用完整條件，封存入口不會帶上未封存條件', async () => {
    const { wrapper, router } = await render()
    const expected = [
      { archiveStatus: 'ACTIVE', todayReturnPool: 'true' },
      { archiveStatus: 'ACTIVE', recurrenceStatus: 'ACTIVE' },
      { archiveStatus: 'ACTIVE', recurrenceStatus: 'PAUSED' },
      { archiveStatus: 'ARCHIVED' },
      { archiveStatus: 'ACTIVE', needsProcessing: 'true' },
      { archiveStatus: 'ACTIVE', neverReviewed: 'true' },
      { archiveStatus: 'ACTIVE', scheduleIssue: 'true' },
    ]
    const items = wrapper.findAll('a.state-item')
    for (const [index, item] of items.entries()) {
      expect(router.resolve(item.attributes('href')!).query).toEqual(expected[index])
      expect(item.attributes('aria-label')).toContain(labels[index])
    }
  })

  it('點擊指標名稱也會進入同一個明細集合', async () => {
    const { wrapper, router } = await render()
    await wrapper.get('a.state-item .metric-label').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/search')
    expect(router.currentRoute.value.query).toEqual({ archiveStatus: 'ACTIVE', todayReturnPool: 'true' })
  })

  it('週期整列與日期整欄可查明細，保留上下界與日期條件', async () => {
    const { wrapper, router } = await render()
    const cadence = wrapper.findAll('.cadence-item')
    expect(router.resolve(cadence[0]!.attributes('href')!).query).toEqual({ archiveStatus: 'ACTIVE', recurrenceStatus: 'ACTIVE', minIntervalDays: '1', maxIntervalDays: '7' })
    expect(router.resolve(cadence[6]!.attributes('href')!).query).toEqual({ archiveStatus: 'ACTIVE', recurrenceStatus: 'ACTIVE', minIntervalDays: '181', maxIntervalDays: '365' })
    expect(cadence[0]!.find('.cadence-label').text()).toContain('短期')
    expect(cadence[1]!.element.tagName).toBe('DIV')
    expect(cadence[1]!.find('.cadence-track i').attributes('style')).toContain('width: 0%')
    expect(router.resolve(wrapper.get('a.forecast-day').attributes('href')!).query).toEqual({ archiveStatus: 'ACTIVE', forecastDate: '2026-12-27' })
    expect(wrapper.get('a.forecast-day').find('.forecast-column').exists()).toBe(true)
    expect(wrapper.get('a.forecast-day').find('.forecast-weekday').exists()).toBe(true)
    expect(wrapper.findAll('.forecast-day')[1]!.element.tagName).toBe('DIV')
    expect(router.resolve(wrapper.get('a.snooze-item').attributes('href')!).query).toEqual({ archiveStatus: 'ACTIVE', minSnoozeCount: '3', maxSnoozeCount: '5' })
    expect(router.resolve(wrapper.findAll('a.snooze-item')[1]!.attributes('href')!).query).toEqual({ archiveStatus: 'ACTIVE', minSnoozeCount: '11' })
  })

  it('全零時保留七個指標與三個延後區間，零筆沒有連結、焦點或重複空資料文字', async () => {
    const snapshot = fixture()
    for (const key of Object.keys(snapshot.state) as Array<keyof typeof snapshot.state>) snapshot.state[key] = 0
    snapshot.cadenceBands.forEach(item => { item.cardCount = 0 })
    snapshot.forecastDays.forEach(item => { item.cardCount = 0 })
    snapshot.snoozeBands.forEach(item => { item.cardCount = 0 })
    const { wrapper } = await render(snapshot)
    expect(wrapper.findAll('.state-item')).toHaveLength(7)
    expect(wrapper.findAll('.snooze-item')).toHaveLength(3)
    expect(wrapper.findAll('.state-item, .cadence-item, .snooze-item').every(item =>
      item.element.tagName === 'DIV' && item.attributes('href') === undefined && item.attributes('tabindex') === undefined && !item.classes('return-link'))).toBe(true)
    expect(wrapper.find('.forecast-empty').text()).toContain('接下來 7 天暫無預定回流')
    expect(wrapper.find('.forecast-empty a').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('目前無卡片')
  })

  it('未來七天無排程但今日有到期卡片時，提供正確範圍的今日回流入口', async () => {
    const snapshot = fixture()
    snapshot.forecastDays.forEach(item => { item.cardCount = 0 })
    const { wrapper, router } = await render(snapshot)
    expect(wrapper.find('.forecast-chart').exists()).toBe(false)
    expect(wrapper.get('.forecast-empty').text()).toContain('已到期卡片仍可能出現在今日回流中')
    await wrapper.get('.forecast-empty a').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.query).toEqual({ archiveStatus: 'ACTIVE', todayReturnPool: 'true' })
  })

  it('每個指標懸浮顯示短 Tooltip，離開後關閉，不使用計算面板', async () => {
    const { wrapper } = await render()
    const item = wrapper.get('a.state-item')
    await item.trigger('mouseenter')
    await vi.waitFor(() => expect(item.attributes('aria-describedby')).toBeTruthy())
    const tooltip = document.getElementById(item.attributes('aria-describedby')!)!
    expect(tooltip.getAttribute('role')).toBe('tooltip')
    expect(tooltip.textContent).toContain('包含先前已到期卡片')
    expect(tooltip.textContent).not.toContain('計算方式')
    expect(wrapper.find('.stat-definitions').exists()).toBe(false)
    expect(wrapper.find('.info-trigger').exists()).toBe(false)
    await item.trigger('mouseleave')
    await vi.waitFor(() => expect(item.attributes('aria-describedby')).toBeUndefined())
  })

  it('鍵盤聚焦可讀說明，Tooltip 不攔截 Enter，Esc 關閉後保留連結焦點', async () => {
    const { wrapper } = await render()
    const item = wrapper.get<HTMLAnchorElement>('a.state-item')
    item.element.focus()
    await vi.waitFor(() => expect(item.attributes('aria-describedby')).toBeTruthy())
    const enter = new KeyboardEvent('keydown', { key: 'Enter', code: 'Enter', bubbles: true, cancelable: true })
    item.element.dispatchEvent(enter)
    expect(enter.defaultPrevented).toBe(false)
    expect(item.attributes('href')).toContain('todayReturnPool=true')
    await item.trigger('keydown', { key: 'Escape', code: 'Escape' })
    await vi.waitFor(() => expect(item.attributes('aria-describedby')).toBeUndefined())
    expect(document.activeElement).toBe(item.element)
  })

  it('零筆項目可懸浮讀取定義，但點擊不會導頁', async () => {
    const snapshot = fixture()
    snapshot.state.todayReturnPoolCount = 0
    const { wrapper, router } = await render(snapshot)
    const item = wrapper.get('.state-item')
    expect(item.element.tagName).toBe('DIV')
    await item.trigger('mouseenter')
    await vi.waitFor(() => expect(item.attributes('aria-describedby')).toBeTruthy())
    expect(document.getElementById(item.attributes('aria-describedby')!)?.textContent).toContain('包含先前已到期卡片')
    await item.trigger('click')
    expect(router.currentRoute.value.path).toBe('/overview/cards')
  })

  it('圖表說明保留獨立小圖示，點擊只顯示 Tooltip，不開啟對話面板', async () => {
    const { wrapper, router } = await render()
    const button = wrapper.get('button[aria-label="說明每次相遇的間隔"]')
    expect(button.element.closest('a')).toBeNull()
    await button.trigger('click')
    await vi.waitFor(() => expect(button.attributes('aria-describedby')).toBeTruthy())
    const tooltip = document.getElementById(button.attributes('aria-describedby')!)!
    expect(tooltip.getAttribute('role')).toBe('tooltip')
    expect(tooltip.textContent).toContain('不是距離下次出現的天數')
    expect(tooltip.querySelector('[role="title"]')).toBeNull()
    expect(router.currentRoute.value.path).toBe('/overview/cards')
  })
})
