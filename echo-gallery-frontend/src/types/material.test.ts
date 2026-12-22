import { describe, expect, it } from 'vitest'
import { materialError, normalizeMaterial } from './material'

describe('泛用素材網址', () => {
  it('正規化邊界空白並保留網址參數、段落及多行備註', () => {
    const input = { url: ' https://example.com/doc?a=1#section ', label: ' ', note: ' 第一行\n第二行 ' }
    expect(materialError(input)).toBeUndefined()
    expect(normalizeMaterial(input)).toEqual({ url: 'https://example.com/doc?a=1#section', label: null, note: '第一行\n第二行' })
  })
  it.each([
    'https://例子.測試/文章?from=all&theme=中文&theme=all&encoded=%2F+a#段落',
    'https://xn--fsqu00a.xn--g6w251d/文章?x=1#段落',
    'https://例子.測試:8443/文章?x=1#段落',
    'https://帳號:密碼@例子.測試/文章',
    'http://[::1]:5173/card/75?from=all#part',
  ])('接受國際化網域並保留原始網址 %s', url => {
    const input = { url: `  ${url}  ` }
    expect(materialError(input)).toBeUndefined()
    expect(normalizeMaterial(input)).toEqual({ url, label: null, note: null })
  })
  it.each(['/card/75', '//example.com', 'javascript:alert(1)', 'file:///tmp/a', 'https://', ''])('拒絕不完整或不支援的網址 %s', url => {
    expect(materialError({ url })).toBeTruthy()
  })
  it('名稱與備註可省略，但有值時受長度限制', () => {
    expect(materialError({ url: 'https://example.com' })).toBeUndefined()
    expect(materialError({ url: 'https://example.com', label: 'a'.repeat(256) })).toBeTruthy()
    expect(materialError({ url: 'https://example.com', note: 'a'.repeat(2001) })).toBeTruthy()
  })
})
