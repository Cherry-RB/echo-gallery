export interface MaterialLink {
  url: string
  label?: string | null
  note?: string | null
}

export interface MaterialItem extends MaterialLink { id?: number }

export function materialError(material: MaterialLink): string | undefined {
  if (!material.url?.trim()) return '請填寫素材網址'
  if (material.url.trim().length > 2048 || (material.label?.trim().length ?? 0) > 255 || (material.note?.trim().length ?? 0) > 2000) return '素材內容超過長度限制'
  try {
    const url = new URL(material.url.trim())
    if (!['http:', 'https:'].includes(url.protocol) || !url.hostname) return '請填寫完整的 http 或 https 網址'
  } catch { return '請填寫完整的 http 或 https 網址' }
}

export function normalizeMaterial(material: MaterialLink): MaterialLink {
  return { url: material.url.trim(), label: material.label?.trim() || null, note: material.note?.trim() || null }
}
