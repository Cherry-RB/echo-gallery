// 固定入口與展開按鈕也占用同一列；選中的領域在收合時仍需可見。
export function fitDomainRow(width: number, fixedWidths: number[], domainWidths: number[], toggleWidth: number, gap: number, selectedIndex = -1) {
  const totalWidth = (items: number[]) => items.reduce((sum, item) => sum + item, 0) + Math.max(0, items.length - 1) * gap
  if (domainWidths.length === 0 || totalWidth([...fixedWidths, ...domainWidths]) <= width) {
    return { overflow: false, indices: domainWidths.map((_, index) => index) }
  }
  const indices = new Set<number>()
  if (selectedIndex >= 0 && selectedIndex < domainWidths.length) indices.add(selectedIndex)
  for (let index = 0; index < domainWidths.length; index++) {
    if (indices.has(index)) continue
    const candidate = [...indices, index]
    if (totalWidth([...fixedWidths, toggleWidth, ...candidate.map(item => domainWidths[item]!)]) > width) break
    indices.add(index)
  }
  return { overflow: true, indices: [...indices].sort((a, b) => a - b) }
}
