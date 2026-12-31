import type { PositionSuitability } from '@/objects/athlete/apiTypes/PositionSuitability'
import { attributeName } from './abilityLabels'

export function Suitability({ fit }: { fit: PositionSuitability }) {
  return (
    <span className="block text-xs leading-5 text-muted">
      {fit.score === null ? '位置未记录' : '适配 ' + fit.score + ' · 熟练度 ' + fit.proficiency}
      {' · '}{fit.attributes.map(([key, value]) => attributeName(key) + ' ' + Math.round(value * 100)).join('、')}
    </span>
  )
}

export const scoreNote = '本位人选需有正熟练度。适配分按熟练度 70% 和三项能力均值 30% 估算，满分 100。'
