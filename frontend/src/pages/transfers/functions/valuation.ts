import snapshot from '../marketValues.json'

const values = new Map(Object.entries(snapshot))

export function valuation(id: string) {
  return values.get(id)
}

export function priceLabel(id: string) {
  const value = valuation(id)
  if (!value) return '暂无估值'
  const { eur } = value
  if (eur >= 100_000_000) return '€' + eur / 100_000_000 + '亿'
  return '€' + (eur / 10_000).toLocaleString('zh-CN') + '万'
}

export function compareValues(a: string, b: string, ascending: boolean) {
  const x = valuation(a)
  const y = valuation(b)
  if (!x || !y) return Number(!!y) - Number(!!x)
  return ascending ? x.eur - y.eur : y.eur - x.eur
}
