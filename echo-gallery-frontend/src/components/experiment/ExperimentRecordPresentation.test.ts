import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus, { ElSelect } from 'element-plus'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { experimentApi } from '../../utils/api/experimentApi'
import Card from './ExperimentRecordCard.vue'
import Reader from './ExperimentRecordReader.vue'
import Editor from './ExperimentRecordEditor.vue'
import AppDialog from '../AppDialog.vue'
import type { ExperimentRecordDto } from '../../types/experiment'

const record: ExperimentRecordDto = {
  id: 1, title: '每日練習', content: '今天畫了十分鐘。',
  recordedOn: '2026-11-21', understandingNode: true, methodCandidate: false, highlight: 'GAIN',
  version: 0, createdAt: '2026-11-21T01:00:00Z', updatedAt: '2026-11-21T02:00:00Z',
  topics: [], linkedTaskCard: null,
}
const wrappers: Array<{ unmount: () => void }> = []
afterEach(() => wrappers.splice(0).forEach(wrapper => wrapper.unmount()))

const dialogStub = {
  name: 'AppDialog', props: ['modelValue', 'title', 'draft', 'draftReady', 'busy', 'scrollBody'], emits: ['opened', 'update:modelValue'],
  template: '<section v-if="modelValue"><header><slot name="header"><h2>{{ title }}</h2></slot></header><slot /><footer><slot name="footer" :request-close="() => $emit(\'update:modelValue\', false)" /></footer></section>',
}
const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
const global = { plugins: [ElementPlus, [VueQueryPlugin, { queryClient }] as [typeof VueQueryPlugin, { queryClient: QueryClient }]], stubs: { AppDialog: dialogStub, CardPickerDialog: true, UseForWork: true, RouterLink: { props: ['to'], template: '<a :href="to"><slot /></a>' } } }

describe('探索紀錄的閱讀與輸入', () => {
  it('可在紀錄草稿中新增試法並選用，既有內容仍保留', async () => {
    const listSpy = vi.spyOn(experimentApi, 'getTemplates').mockResolvedValue({ content: [], totalPages: 0 } as never)
    const createSpy = vi.spyOn(experimentApi, 'createTemplate').mockResolvedValue({ id: 24, experimentId: 123, method: '先散步五分鐘' } as never)
    const wrapper = mount(Editor, { props: { modelValue: true, experimentId: 123 }, global })
    wrappers.push(wrapper)
    expect(wrapper.get('.method-field-label .create-method-trigger').text()).toBe('＋新增試法')
    await wrapper.get('textarea[aria-label="紀錄內容"]').setValue('今天有出門')
    await wrapper.findAll('button').find(button => button.text().includes('新增試法'))!.trigger('click')
    await wrapper.get('textarea[placeholder="例如：每次出門先散步五分鐘"]').setValue('先散步五分鐘')
    await wrapper.findAll('button').find(button => button.text() === '新增並選用')!.trigger('click')
    await flushPromises()
    expect(createSpy).toHaveBeenCalledWith(expect.objectContaining({ experimentId: 123, method: '先散步五分鐘' }))
    expect(wrapper.getComponent(AppDialog).props('draft')).toMatchObject({ linkedTemplateId: 24, content: '今天有出門' })
    expect(wrapper.findAllComponents({ name: 'ElOption' }).some(option => option.props('label') === '先散步五分鐘')).toBe(true)
    expect(wrapper.emitted('save')).toBeUndefined()
    listSpy.mockRestore(); createSpy.mockRestore(); queryClient.clear()
  })
  it('工作區試法脈絡只帶入試法，不帶入模板其他預設', async () => {
    const wrapper = mount(Editor, { props: { modelValue: true, initialMethod: { id: 9, method: '散步', archived: false }, initialTaskId: 3 }, global })
    wrappers.push(wrapper)
    const draft = wrapper.getComponent(AppDialog).props('draft') as { linkedTemplateId: number; linkedTaskCardId: number; content: string }
    expect(draft.linkedTemplateId).toBe(9)
    expect(draft.linkedTaskCardId).toBe(3)
    expect(draft.content).toBe('')
  })
  it('編輯沒有試法的既有紀錄時，不套用目前試法篩選', () => {
    const wrapper = mount(Editor, { props: { modelValue: true, record, references: [], initialMethod: { id: 9, method: '散步', archived: false } }, global })
    wrappers.push(wrapper)
    expect((wrapper.getComponent(AppDialog).props('draft') as { linkedTemplateId: number | null }).linkedTemplateId).toBeNull()
  })
  it('可改選試法而不覆寫紀錄內容，清除原關聯時明確送出解除', async () => {
    const longMethod = '試法'.repeat(500)
    const spy = vi.spyOn(experimentApi, 'getTemplates').mockResolvedValue({ content: [{ id: 8, method: longMethod }], totalPages: 1 } as never)
    const oldRecord = { ...record, linkedTemplate: { id: 7, method: '封存試法', archived: true } }
    const wrapper = mount(Editor, { props: { modelValue: true, experimentId: 123, record: oldRecord, references: [] }, global })
    wrappers.push(wrapper)
    await flushPromises()
    const draft = wrapper.getComponent(AppDialog).props('draft') as { linkedTemplateId: number | null; content: string }
    expect(draft.linkedTemplateId).toBe(7)
    const select = wrapper.findAllComponents(ElSelect).find(item => item.props('modelValue') === 7)!
    expect(select.exists()).toBe(true)
    expect(select.props('fitInputWidth')).toBe(true)
    expect(select.props('popperClass')).toBe('record-method-dropdown')
    expect(select.findAllComponents({ name: 'ElOption' }).some(option => option.props('label') === longMethod)).toBe(true)
    select.vm.$emit('update:modelValue', 8)
    await flushPromises()
    expect(draft.content).toBe(record.content)
    await wrapper.findAll('button').find(button => button.text() === '儲存紀錄')!.trigger('click')
    expect(wrapper.emitted('save')![0]![0]).toMatchObject({ linkedTemplateId: 8 })
    select.vm.$emit('update:modelValue', null)
    await flushPromises()
    await wrapper.findAll('button').find(button => button.text() === '儲存紀錄')!.trigger('click')
    expect(wrapper.emitted('save')![1]![0]).toMatchObject({ clearLinkedTemplate: true })
    spy.mockRestore(); queryClient.clear()
  })
  it('新增時帶入探索脈絡，並可移除預填的研究問題', async () => {
    const wrapper = mount(Editor, { props: { modelValue: true, initialTopicIds: [2], initialTaskId: 3 }, global })
    wrappers.push(wrapper)
    await flushPromises()
    const draft = wrapper.getComponent(AppDialog).props('draft') as { topicIds: number[]; linkedTaskCardId: number | null }
    expect(draft.topicIds).toEqual([2])
    expect(draft.linkedTaskCardId).toBe(3)
    expect(wrapper.findAll('.el-form-item').filter(item => item.text().includes('關聯研究問題'))).toHaveLength(1)
    expect(wrapper.get('.record-advanced').text()).not.toContain('關聯研究問題')
    draft.linkedTaskCardId = null
    await wrapper.get('textarea[aria-label="紀錄內容"]').setValue('本次觀察')
    await wrapper.findAll('button').find(button => button.text() === '儲存紀錄')!.trigger('click')
    expect(wrapper.emitted('save')![0]![0]).toMatchObject({ topicIds: [2], linkedTaskCardId: null })
  })
  it('長摘要交由 CSS 依行數收束，開啟閱讀仍傳回完整紀錄', async () => {
    const longRecord = { ...record, content: '練習🙂'.repeat(60) }
    const wrapper = mount(Card, { props: { record: longRecord }, global })
    wrappers.push(wrapper)
    const preview = wrapper.get('.content').text()
    expect(preview).toBe(longRecord.content)
    expect(wrapper.get('.content').classes()).toContain('content')
    expect(wrapper.get('.record-footer time').text()).toBe(record.recordedOn)
    await wrapper.get('article').trigger('keydown', { key: 'Enter' })
    expect(wrapper.emitted('read')).toEqual([[longRecord]])
  })

  it('更多選單內的鍵盤與點擊不會開啟外層卡片', async () => {
    const wrapper = mount(Card, { props: { record }, global })
    wrappers.push(wrapper)
    const button = wrapper.get('button[aria-label="探索紀錄操作"]')
    await button.trigger('keydown', { key: 'Enter' })
    await button.trigger('keydown', { key: ' ' })
    await button.trigger('click')
    expect(wrapper.emitted('read')).toBeUndefined()
  })

  it('新增草稿以內容作為主要輸入，不預填已刪除的做法欄位', async () => {
    const wrapper = mount(Editor, { props: { modelValue: true }, global })
    wrappers.push(wrapper)
    await flushPromises()
    expect((wrapper.get('input[aria-label="紀錄標題"]').element as HTMLInputElement).value).toBe('')
    expect((wrapper.get('textarea[aria-label="紀錄內容"]').element as HTMLTextAreaElement).value).toBe('')
    await wrapper.get('textarea[aria-label="紀錄內容"]').setValue('做法：先畫五分鐘')
    await wrapper.findAll('button').find(button => button.text() === '儲存紀錄')!.trigger('click')
    expect(wrapper.emitted('save')![0]![0]).toMatchObject({
      title: null, content: '做法：先畫五分鐘', understandingNode: false,
      methodCandidate: false, highlight: 'GENERAL', topicIds: [], expectedVersion: undefined,
    })
  })

  it('額外主題以數量標籤收束，避免擠壓日期', () => {
    const wrapper = mount(Card, {
      props: {
        record: {
          ...record,
          topics: [
            { id: 1, name: '寫作', pinnedSlot: null, displayOrder: 1, createdAt: '' },
            { id: 2, name: '素材', pinnedSlot: null, displayOrder: 2, createdAt: '' },
            { id: 3, name: '靈感', pinnedSlot: null, displayOrder: 3, createdAt: '' },
          ],
        },
      },
      global,
    })
    wrappers.push(wrapper)
    expect(wrapper.get('.record-tags').text()).toContain('寫作')
    expect(wrapper.get('.record-tags').text()).toContain('+2')
    expect(wrapper.get('.record-footer time').text()).toBe(record.recordedOn)
  })

  it.each([
    { title: '只有標題', content: null },
    { title: null, content: '只有內容' },
  ])('單一文字欄位紀錄可完整閱讀：$title $content', async fields => {
    const wrapper = mount(Reader, { props: { modelValue: true, record: { ...record, ...fields } }, global })
    wrappers.push(wrapper)
    const contentSections = wrapper.findAll('.record-body')
    expect(contentSections).toHaveLength(Number(Boolean(fields.content)))
    expect(wrapper.get('.record-timestamps').text()).toContain('紀錄日期2026-11-21')
    expect(wrapper.get('.record-timestamps').text()).toContain('建立')
    expect(wrapper.get('.reader-summary').text()).not.toContain('建立')
    expect(wrapper.find('details').exists()).toBe(false)
    await wrapper.findAll('button').find(button => button.text() === '編輯紀錄')!.trigger('click')
    expect(wrapper.emitted('edit')).toHaveLength(1)
  })

  it('閱讀彈窗啟用可捲動內容區，避免手機版頁尾覆蓋時間資訊', () => {
    const wrapper = mount(Reader, { props: { modelValue: true, record }, global })
    wrappers.push(wrapper)
    expect(wrapper.getComponent(AppDialog).props('scrollBody')).toBe('')
  })

  it('編輯時等待既有參考資料載入，並以卡片標題呈現且保存原關聯', async () => {
    const wrapper = mount(Editor, {
      props: { modelValue: true, record, referencesLoading: true },
      global,
    })
    wrappers.push(wrapper)
    await flushPromises()

    const save = () => wrapper.findAll('button').find(button => button.text() === '儲存紀錄')!
    expect(wrapper.get('.reference-load-state').text()).toContain('正在載入既有參考資料')
    expect(wrapper.getComponent(AppDialog).props('draftReady')).toBe(false)
    expect(save().attributes('disabled')).toBeDefined()

    await wrapper.setProps({
      referencesLoading: false,
      references: [{
        id: 4,
        url: 'https://example.com/card/12',
        note: null,
        label: null,
        createdAt: '2026-11-21T01:00:00Z',
      }],
    })
    await flushPromises()

    expect(wrapper.get<HTMLInputElement>('.material-fields input').element.value).toBe('https://example.com/card/12')
    expect(wrapper.getComponent(AppDialog).props('draftReady')).toBe(true)
    expect(save().attributes('disabled')).toBeUndefined()
    await save().trigger('click')
    expect(wrapper.emitted('save')![0]![0]).toMatchObject({
      references: [{ id: 4, url: 'https://example.com/card/12', label: null, note: null }],
    })
  })

  it('既有參考資料載入失敗時鎖住保存並提供重試', async () => {
    const wrapper = mount(Editor, {
      props: { modelValue: true, record, referencesError: true },
      global,
    })
    wrappers.push(wrapper)
    await flushPromises()

    expect(wrapper.get('.reference-load-state').text()).toContain('無法載入既有參考資料')
    await wrapper.findAll('button').find(button => button.text() === '重新載入')!.trigger('click')
    expect(wrapper.emitted('retryReferences')).toHaveLength(1)
    expect(wrapper.findAll('button').find(button => button.text() === '儲存紀錄')!.attributes('disabled')).toBeDefined()
  })

  it('內容是預設可見的主要欄位，更多整理選項預設收合', async () => {
    const wrapper = mount(Editor, { props: { modelValue: true }, global })
    wrappers.push(wrapper)
    await flushPromises()
    const save = () => wrapper.findAll('button').find(button => button.text() === '儲存紀錄')!
    expect(save().attributes('disabled')).toBeDefined()
    await wrapper.get('textarea[aria-label="紀錄內容"]').setValue('新的紀錄')
    expect(wrapper.find('.record-advanced').exists()).toBe(true)
    expect(wrapper.get('.record-advanced').attributes('open')).toBeUndefined()
    expect(save().attributes('disabled')).toBeUndefined()
    await save().trigger('click')
    const payload = wrapper.emitted('save')![0]![0] as Record<string, unknown>
    expect(payload.content).toBe('新的紀錄')
  })

  it('開啟後聚焦內容，儲存中無法再次送出', async () => {
    const wrapper = mount(Editor, { props: { modelValue: true }, attachTo: document.body, global })
    wrappers.push(wrapper)
    await flushPromises()
    wrapper.getComponent(AppDialog).vm.$emit('opened')
    await flushPromises()
    expect(document.activeElement).toBe(wrapper.get('textarea').element)
    await wrapper.get('textarea').setValue('保留草稿')
    await wrapper.setProps({ saving: true })
    await wrapper.get('form').trigger('submit')
    expect(wrapper.emitted('save')).toBeUndefined()
    expect((wrapper.get('textarea').element as HTMLTextAreaElement).value).toBe('保留草稿')
  })

  it('編輯紀錄時可在同一份草稿調整主題', async () => {
    const topics = [
      { id: 1, name: '開始阻力', pinnedSlot: 1, displayOrder: 1, createdAt: '' },
      { id: 2, name: '練習節奏', pinnedSlot: null, displayOrder: 2, createdAt: '' },
    ]
    const wrapper = mount(Editor, { props: { modelValue: true, record: { ...record, topics: [topics[0]!] }, references: [], topicOptions: topics }, global })
    wrappers.push(wrapper)
    await flushPromises()
    const topicSelect = wrapper.findAllComponents(ElSelect).find(item => item.props('placeholder') === '選擇探索主題')!
    expect(topicSelect.props('modelValue')).toEqual([1])
    topicSelect.vm.$emit('update:modelValue', [2])
    await wrapper.findAll('button').find(button => button.text() === '儲存紀錄')!.trigger('click')
    expect((wrapper.emitted('save')![0]![0] as { topicIds: number[] }).topicIds).toEqual([2])
  })
})
