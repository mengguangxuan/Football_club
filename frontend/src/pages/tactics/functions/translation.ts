import type { TranslationItem } from '@/objects/tactics/apiTypes/TranslationResult'
import type { CoachTactic } from '@/objects/tactics/directives/CoachTactic'

export function selectProposals(items: TranslationItem[]) {
  return items.map(({ translation }) => 'Proposed' in translation)
}

export function adoptItems(items: TranslationItem[], selected: boolean[]) {
  const entries: CoachTactic[] = []
  const remaining: TranslationItem[] = []
  items.forEach((item, index) => {
    if (!selected[index] || !('Proposed' in item.translation)) {
      remaining.push(item)
      return
    }
    const { name, rules, runLimits } = item.translation.Proposed
    entries.push({ id: crypto.randomUUID(), name, instruction: item.source, rules, runLimits })
  })
  return { entries, remaining, instruction: remaining.map((item) => item.source).join('\n') }
}
