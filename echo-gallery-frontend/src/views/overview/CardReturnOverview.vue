<script setup lang="ts">
import { computed, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { ElTooltip, type TooltipInstance } from 'element-plus'
import { useQuery } from '@tanstack/vue-query'
import { InfoFilled } from '@element-plus/icons-vue'
import PageHeader from '../../components/ui/PageHeader.vue'
import SidePanel from '../../components/ui/SidePanel.vue'
import { cardReturnApi } from '../../utils/api/cardReturnApi'
import { cardSearchLocation } from '../../utils/cardOverviewNavigation'
import type { CardSearchParams } from '../../types/card'

const { data: snapshot, isLoading, isError, refetch } = useQuery({
  queryKey: ['collection', 'card-return'],
  queryFn: cardReturnApi.get,
})
const itemTooltips = ref<TooltipInstance[]>([])
const cadenceTooltip = ref<TooltipInstance>()
const forecastTooltip = ref<TooltipInstance>()
const snoozeTooltip = ref<TooltipInstance>()
const tooltipStyle = { maxWidth: 'min(280px, calc(100vw - 32px))' }
const hideTooltips = () => {
  for (const tooltip of [...itemTooltips.value, cadenceTooltip.value, forecastTooltip.value, snoozeTooltip.value]) tooltip?.hide()
}
const searchLocation = (filters: CardSearchParams) => cardSearchLocation({ archiveStatus: 'ACTIVE', ...filters })
interface StateItem {
  key: string
  label: string
  value: number
  description: string
  filters: CardSearchParams
}
const stateItems = computed<StateItem[]>(() => snapshot.value ? [
  { key: 'today-return', label: '今日回流', value: snapshot.value.state.todayReturnPoolCount,
    description: '今日已提供或符合今日回流條件的卡片，包含先前已到期卡片。', filters: { todayReturnPool: true } },
  { key: 'recurring', label: '回流中', value: snapshot.value.state.recurringCardCount,
    description: '已設定週期與下次排程的未封存卡片。', filters: { recurrenceStatus: 'ACTIVE' } },
  { key: 'paused', label: '暫停中', value: snapshot.value.state.pausedCardCount,
    description: '週期與下次排程皆已清空的未封存卡片。', filters: { recurrenceStatus: 'PAUSED' } },
  { key: 'archived', label: '已封存', value: snapshot.value.state.archivedCardCount,
    description: '已封存、不再主動回流的卡片。', filters: { archiveStatus: 'ARCHIVED' } },
  { key: 'processing', label: '待整理', value: snapshot.value.state.needsProcessingCardCount,
    description: '標記待整理的未封存卡片，也可能正在回流或暫停中。', filters: { needsProcessing: true } },
  { key: 'never-reviewed', label: '從未回顧', value: snapshot.value.state.neverReviewedCardCount,
    description: '尚無回顧時間紀錄的未封存卡片，不代表從未閱讀。', filters: { neverReviewed: true } },
  { key: 'schedule-issue', label: '排程需留意', value: snapshot.value.state.scheduleIssueCardCount,
    description: '未封存卡片的週期與下次排程，其中一項缺漏。', filters: { scheduleIssue: true } },
] : [])
const cadenceDefinitions: Record<string, { label: string; range: string; min: number; max: number }> = {
  '1-7': { label: '短期', range: '1–7 天', min: 1, max: 7 },
  '8-14': { label: '短期', range: '8–14 天', min: 8, max: 14 },
  '15-30': { label: '中期', range: '15–30 天', min: 15, max: 30 },
  '31-60': { label: '中期', range: '31–60 天', min: 31, max: 60 },
  '61-90': { label: '長期', range: '61–90 天', min: 61, max: 90 },
  '91-180': { label: '長期', range: '91–180 天', min: 91, max: 180 },
  '181+': { label: '長期醞釀', range: '181 天以上', min: 181, max: 365 },
}
const cadenceBands = computed(() => (snapshot.value?.cadenceBands ?? []).map(item => ({ ...item, ...cadenceDefinitions[item.key] })))
const largestCadenceValue = computed(() => Math.max(...cadenceBands.value.map(item => item.cardCount), 1))
const totalForecast = computed(() => (snapshot.value?.forecastDays ?? []).reduce((total, day) => total + day.cardCount, 0))
const forecastDays = computed(() => (snapshot.value?.forecastDays ?? []).map(day => ({
  ...day,
  dateLabel: new Intl.DateTimeFormat('zh-TW', { month: 'numeric', day: 'numeric' }).format(new Date(`${day.date}T00:00:00`)),
  dayLabel: new Intl.DateTimeFormat('zh-TW', { weekday: 'short' }).format(new Date(`${day.date}T00:00:00`)),
})))
const largestForecastValue = computed(() => Math.max(...forecastDays.value.map(day => day.cardCount), 1))
const snoozeDefinitions: Record<string, { label: string; min: number; max?: number }> = {
  '3-5': { label: '稍後 3–5 次', min: 3, max: 5 },
  '6-10': { label: '稍後 6–10 次', min: 6, max: 10 },
  '11+': { label: '稍後超過 10 次', min: 11 },
}
const snoozeBands = computed(() => (snapshot.value?.snoozeBands ?? []).map(item => ({ ...item, ...snoozeDefinitions[item.key] })))
</script>

<template>
  <section class="card-return-page app-page app-page--workspace" @keydown.esc.stop="hideTooltips">
    <PageHeader class="page-header" title="回流狀態" description="有些收藏正等待回流，有些暫時歇下。看看卡片如今的狀態與回流安排。" />
    <div v-if="isLoading" class="overview-state">正在整理卡片與回流資料…</div>
    <el-result v-else-if="isError" icon="error" title="暫時無法取得卡片與回流資料" sub-title="請稍後再試。">
      <template #extra><el-button type="primary" @click="refetch()">重新載入</el-button></template>
    </el-result>

    <div v-else-if="snapshot" class="return-workspace app-workspace app-workspace--edge-to-edge">
      <div class="page-stack app-stack">
        <section class="panel state-panel" aria-labelledby="card-return-state-title">
          <div class="section-heading">
            <div><span class="section-eyebrow">此刻</span><h2 id="card-return-state-title">館藏卡片的此刻光景</h2></div>
          </div>
          <div class="state-grid">
            <ElTooltip v-for="item in stateItems" :key="item.key" ref="itemTooltips" :content="item.description" placement="top" effect="dark"
              :trigger="['hover', 'focus']" :trigger-keys="[]" :show-after="250" :hide-after="0" :enterable="false" :popper-style="tooltipStyle">
              <component :is="item.value > 0 ? RouterLink : 'div'" class="state-item" :class="{ 'return-link': item.value > 0 }"
                :to="item.value > 0 ? searchLocation(item.filters) : undefined"
                :aria-label="item.value > 0 ? `查看${item.label}的 ${item.value} 張卡片` : `${item.label}：0 張`">
                <strong class="metric-value">{{ item.value }}</strong><span class="metric-unit">張</span>
                <small class="metric-label">{{ item.label }}</small>
              </component>
            </ElTooltip>
          </div>
        </section>

        <div class="return-grid">
          <section class="panel cadence-panel" aria-labelledby="card-return-cadence-title">
            <div class="section-heading">
              <div><span class="section-eyebrow">回流節奏</span><h2 id="card-return-cadence-title">每次相遇的間隔</h2></div>
              <ElTooltip ref="cadenceTooltip" content="這是設定的回流週期，不是距離下次出現的天數；只計未封存且回流中的卡片。" placement="top" effect="dark"
                :trigger="['hover', 'focus']" :trigger-keys="[]" :show-after="250" :hide-after="0" :enterable="false" :popper-style="tooltipStyle">
                <button type="button" class="info-icon" aria-label="說明每次相遇的間隔" @click="cadenceTooltip?.onOpen($event)"><InfoFilled aria-hidden="true" /></button>
              </ElTooltip>
            </div>
            <div class="cadence-list">
              <ElTooltip v-for="item in cadenceBands" :key="item.key" ref="itemTooltips" :content="`回流週期為${item.range}的未封存卡片。長條以卡片最多的一組為比例基準。`" placement="top" effect="dark"
                :trigger="['hover', 'focus']" :trigger-keys="[]" :show-after="250" :hide-after="0" :enterable="false" :popper-style="tooltipStyle">
                <component :is="item.cardCount > 0 ? RouterLink : 'div'" class="cadence-item" :class="{ 'return-link': item.cardCount > 0 }"
                  :to="item.cardCount > 0 ? searchLocation({ recurrenceStatus: 'ACTIVE', minIntervalDays: item.min, maxIntervalDays: item.max }) : undefined"
                  :aria-label="item.cardCount > 0 ? `查看週期 ${item.range}的 ${item.cardCount} 張卡片` : `週期 ${item.range}：0 張`">
                  <span class="cadence-label"><span>{{ item.label }}</span><strong>{{ item.range }}</strong></span>
                  <span class="cadence-track" aria-hidden="true"><i :style="{ width: `${item.cardCount / largestCadenceValue * 100}%` }" /></span>
                  <span class="cadence-value"><strong class="metric-value">{{ item.cardCount }}</strong><span>張</span></span>
                </component>
              </ElTooltip>
            </div>
          </section>

          <SidePanel class="forecast-panel" aria-labelledby="card-return-forecast-title">
            <div class="section-heading">
              <div><span class="section-eyebrow">接下來 7 天</span><h2 id="card-return-forecast-title">即將重逢 · {{ totalForecast }} 張</h2></div>
              <ElTooltip ref="forecastTooltip" content="含今天、不含先前已到期卡片；依目前下次排程預估，回顧或延後後會變動。" placement="top" effect="dark"
                :trigger="['hover', 'focus']" :trigger-keys="[]" :show-after="250" :hide-after="0" :enterable="false" :popper-style="tooltipStyle">
                <button type="button" class="info-icon" aria-label="說明接下來七天的回流安排" @click="forecastTooltip?.onOpen($event)"><InfoFilled aria-hidden="true" /></button>
              </ElTooltip>
            </div>
            <div v-if="totalForecast > 0" class="forecast-chart" aria-label="未來七天預計回流卡片數">
              <ElTooltip v-for="day in forecastDays" :key="day.date" ref="itemTooltips" :content="`${day.date} 目前預定回流 ${day.cardCount} 張卡片。`" placement="top" effect="dark"
                :trigger="['hover', 'focus']" :trigger-keys="[]" :show-after="250" :hide-after="0" :enterable="false" :popper-style="tooltipStyle">
                <component :is="day.cardCount > 0 ? RouterLink : 'div'" class="forecast-day" :class="{ 'return-link': day.cardCount > 0 }"
                  :to="day.cardCount > 0 ? searchLocation({ forecastDate: day.date }) : undefined"
                  :aria-label="day.cardCount > 0 ? `查看 ${day.date} 預定回流的 ${day.cardCount} 張卡片` : `${day.date} 預定回流：0 張`">
                  <strong class="metric-value">{{ day.cardCount }}</strong>
                  <span class="forecast-column" aria-hidden="true"><i :style="{ height: day.cardCount === 0 ? '0%' : `${Math.max(8, day.cardCount / largestForecastValue * 100)}%` }" /></span>
                  <span class="forecast-weekday">{{ day.dayLabel }}</span><small>{{ day.dateLabel }}</small>
                </component>
              </ElTooltip>
            </div>
            <div v-else class="forecast-empty" role="status">
              <p>接下來 7 天暫無預定回流</p>
              <span>已到期卡片仍可能出現在今日回流中。</span>
              <RouterLink v-if="snapshot.state.todayReturnPoolCount > 0" class="empty-return-link return-link" :to="searchLocation({ todayReturnPool: true })">查看今日回流</RouterLink>
            </div>
          </SidePanel>
        </div>

        <section class="panel snooze-panel" aria-labelledby="card-return-snooze-title">
          <div class="section-heading">
            <div><span class="section-eyebrow">稍後再看</span><h2 id="card-return-snooze-title">一再留待下回的收藏</h2></div>
            <ElTooltip ref="snoozeTooltip" content="只計未封存卡片，包含暫停中的卡片；完成回顧後，連續延後次數歸零。" placement="top" effect="dark"
              :trigger="['hover', 'focus']" :trigger-keys="[]" :show-after="250" :hide-after="0" :enterable="false" :popper-style="tooltipStyle">
              <button type="button" class="info-icon" aria-label="說明稍後再看的次數" @click="snoozeTooltip?.onOpen($event)"><InfoFilled aria-hidden="true" /></button>
            </ElTooltip>
          </div>
          <div class="snooze-grid">
            <ElTooltip v-for="item in snoozeBands" :key="item.key" ref="itemTooltips" :content="`${item.label.replace('稍後', '連續延後')}的未封存卡片；完成回顧後次數歸零。`" placement="top" effect="dark"
              :trigger="['hover', 'focus']" :trigger-keys="[]" :show-after="250" :hide-after="0" :enterable="false" :popper-style="tooltipStyle">
              <component :is="item.cardCount > 0 ? RouterLink : 'div'" class="snooze-item" :class="{ 'return-link': item.cardCount > 0 }"
                :to="item.cardCount > 0 ? searchLocation({ minSnoozeCount: item.min, maxSnoozeCount: item.max }) : undefined"
                :aria-label="item.cardCount > 0 ? `查看${item.label}的 ${item.cardCount} 張卡片` : `${item.label}：0 張`">
                <strong class="metric-value">{{ item.cardCount }}<span class="metric-unit">張</span></strong>
                <small class="metric-label">{{ item.label }}</small>
              </component>
            </ElTooltip>
          </div>
        </section>
      </div>
    </div>
  </section>
</template>

<style scoped>
.page-header { margin-bottom: var(--space-lg); }
.overview-state { padding: 48px 0; color: var(--el-text-color-secondary); text-align: center; }
.panel { border: 1px solid var(--el-border-color-light); border-radius: 8px; background: var(--el-bg-color); }
.panel { padding: var(--panel-padding); }
.section-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.section-eyebrow { display: block; color: var(--el-text-color-secondary); font-size: var(--type-meta); font-weight: 600; letter-spacing: .06em; text-transform: uppercase; }
.section-heading h2 { margin: 4px 0 0; color: var(--el-text-color-primary); font-size: var(--type-section-title); }
.info-icon { margin-top: 4px; color: var(--el-text-color-placeholder); cursor: help; }
.state-grid { display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); margin-top: 16px; }
.state-item { display: block; min-width: 0; padding: 3px 14px; border-left: 1px solid var(--el-border-color-lighter); }
.state-item:first-child { padding-left: 0; border-left: 0; }
.state-item:last-child { padding-right: 0; }
.state-item strong, .snooze-item > strong { color: var(--el-text-color-primary); font-size: 25px; font-variant-numeric: tabular-nums; }
.state-item > span, .snooze-item > strong > span { margin-left: 3px; color: var(--el-text-color-secondary); font-size: var(--type-meta); font-weight: 400; }
.state-item small, .snooze-item small { display: block; margin-top: 5px; color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.return-grid { display: grid; grid-template-columns: minmax(0, 1.25fr) minmax(300px, .75fr); gap: 16px; }
.cadence-list { display: flex; flex-direction: column; gap: 10px; margin-top: 18px; }
.cadence-item { display: grid; grid-template-columns: 116px minmax(80px, 1fr) 42px; column-gap: 12px; align-items: center; }
.cadence-label { display: flex; flex-direction: column; gap: 1px; }
.cadence-label span { color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.cadence-label strong { color: var(--el-text-color-primary); font-size: var(--type-ui); font-weight: 600; }
.cadence-track { height: 7px; overflow: hidden; border-radius: 99px; background: var(--el-fill-color); }
.cadence-track i { display: block; height: 100%; border-radius: inherit; background: var(--el-color-primary-light-3); }
.cadence-value { text-align: right; white-space: nowrap; }
.cadence-value strong { color: var(--el-text-color-primary); font-size: var(--type-ui); font-variant-numeric: tabular-nums; }
.cadence-value span { margin-left: 2px; color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.forecast-chart { display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); align-items: end; gap: 8px; min-height: 166px; margin-top: 18px; }
.forecast-day { display: flex; flex-direction: column; align-items: center; min-width: 0; gap: 4px; }
.forecast-day > strong { color: var(--el-text-color-primary); font-size: var(--type-ui); font-variant-numeric: tabular-nums; }
.forecast-column { display: flex; align-items: flex-end; width: 100%; height: 76px; border-bottom: 1px solid var(--el-border-color-light); }
.forecast-column i { display: block; width: 100%; border-radius: 4px 4px 0 0; background: var(--el-color-primary-light-3); }
.forecast-day > span { color: var(--el-text-color-primary); font-size: var(--type-meta); white-space: nowrap; }
.forecast-day > small { color: var(--el-text-color-secondary); font-size: 11px; white-space: nowrap; }
.snooze-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); margin-top: 16px; }
.snooze-item { display: block; min-width: 0; padding: 3px 20px; border-left: 1px solid var(--el-border-color-lighter); }
.snooze-item:first-child { padding-left: 0; border-left: 0; }
@media (min-width: 601px) and (max-width: 900px) { .state-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px 0; } .state-item:nth-child(3n + 1) { padding-left: 0; border-left: 0; } .return-grid { grid-template-columns: 1fr; } }
@media (max-width: 600px) { .page-header { margin-bottom: var(--space-4); } .panel { padding: var(--panel-padding); border-radius: var(--panel-radius); } .return-grid { grid-template-columns: minmax(0, 1fr); } .state-grid, .snooze-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0; } .state-item, .snooze-item { padding: 10px; border-left: 0; border-top: 1px solid var(--el-border-color-lighter); } .state-item:first-child, .state-item:nth-child(2), .snooze-item:first-child, .snooze-item:nth-child(2) { border-top: 0; } .state-item:nth-child(odd), .snooze-item:nth-child(odd) { padding-left: 0; } .state-item:nth-child(even), .snooze-item:nth-child(even) { border-left: 1px solid var(--el-border-color-lighter); } .state-item:last-child { padding-right: 10px; } .cadence-item { grid-template-columns: 104px minmax(50px, 1fr) 36px; column-gap: 8px; } .forecast-chart { gap: 5px; } .forecast-day > span { font-size: 11px; } .forecast-day > small { font-size: 10px; }  }
.return-link { color: inherit; text-decoration: none; cursor: pointer; }
.return-link:link, .return-link:visited, .return-link:hover, .return-link:active, .return-link:focus-visible { text-decoration: none; }
.return-link:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
.info-icon { position: relative; display: inline-flex; flex: 0 0 auto; width: 14px; height: 14px; padding: 0; border: 0; background: transparent; line-height: 1; }
.info-icon::before { position: absolute; inset: -8px; content: ''; }
.info-icon svg { display: block; width: 14px; height: 14px; }
.info-icon:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 3px; }
.snooze-item > strong > .metric-unit { margin-left: 3px; color: var(--el-text-color-secondary); font-size: var(--type-meta); font-weight: 400; }
.forecast-empty { display: flex; min-height: 166px; flex-direction: column; align-items: center; justify-content: center; gap: var(--space-xs); margin-top: 18px; color: var(--el-text-color-secondary); font-size: var(--type-meta); text-align: center; }
.forecast-empty p { margin: 0; color: var(--el-text-color-regular); font-size: var(--type-ui); }
.empty-return-link { display: inline-flex; min-height: 44px; align-items: center; padding: 0 var(--space-sm); color: var(--el-text-color-regular); }
@media (hover: hover) {
  .return-link:hover .metric-value, .empty-return-link:hover { color: var(--el-color-primary); }
  .info-icon:hover { color: var(--el-text-color-regular); }
}
@media (pointer: coarse) { .info-icon::before { inset: -15px; } }
</style>
