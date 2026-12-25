import { mount } from '@vue/test-utils'
import { expect, it } from 'vitest'
import ThinkingRelationList from './ThinkingRelationList.vue'

it('完整清單搜尋側欄未顯示的項目，移除最後一頁項目後回到有效頁', async () => {
  const items = Array.from({ length: 11 }, (_, index) => ({ id: index, label: '素材 ' + (index + 1) }))
  const wrapper = mount(ThinkingRelationList<(typeof items)[number]>, {
    props: { items, label: '素材', empty: '尚未加入素材', itemKey: item => item.id, searchText: item => item.label },
    slots: { default: '<span>{{ params.item.label }}</span>' },
    global: { stubs: {
      AppDialog: { template: '<section class="complete-list"><slot /></section>' },
      'el-button': { template: '<button><slot /></button>' },
      'el-input': { props: ['modelValue'], emits: ['update:modelValue'],
        template: '<input :value="modelValue" @input="$emit(\'update:modelValue\', $event.target.value)" />' },
      'el-pagination': { emits: ['update:currentPage'],
        template: '<button @click="$emit(\'update:currentPage\', 2)">下一頁</button>' },
    } },
  })

  expect(wrapper.findAll('li')).toHaveLength(5)
  await wrapper.get('button').trigger('click')
  const full = wrapper.get('.complete-list')
  expect(full.findAll('li')).toHaveLength(10)
  await full.get('input').setValue('素材 11')
  expect(full.findAll('li').map(item => item.text())).toEqual(['素材 11'])
  await full.get('input').setValue('')
  await full.get('button').trigger('click')
  expect(full.findAll('li').map(item => item.text())).toEqual(['素材 11'])
  await wrapper.setProps({ items: items.slice(0, 10) })
  expect(full.findAll('li')).toHaveLength(10)
  wrapper.unmount()
})
