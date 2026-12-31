import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { FormationSlot } from '@/objects/tactics/FormationSlot'
import type { Tactic } from '@/objects/tactics/Tactic'
import type { TeamInstructions } from '@/objects/tactics/TeamInstructions'
import type { Rule, RunLimit } from '@/objects/tactics/directives/CoachTactic'
import { positionLabels } from '@/ui/career/players'
import { actions, describe, targetName } from './review'

const percent = new Intl.NumberFormat('zh-CN', { style: 'percent', maximumSignificantDigits: 15 })

const labels: Record<keyof TeamInstructions, string> = {
  defenseWidth: '防守宽度', offenseDepth: '进攻纵深', offenseWidth: '进攻宽度', defenseDepth: '防守纵深',
  offenseOwnHalf: '进攻回收程度', defenseOwnHalf: '防守回收程度',
  offenseMidfieldFocus: '进攻中场重心', defenseMidfieldFocus: '防守中场重心',
  offenseMidfieldFocusStrength: '进攻中场重心强度', defenseMidfieldFocusStrength: '防守中场重心强度',
  offenseSideFocusStrength: '进攻控球态势权重', defenseSideFocusStrength: '防守控球态势权重',
  offenseMicroFocusStrength: '进攻局部聚集强度', defenseMicroFocusStrength: '防守局部聚集强度',
  dribbleCenterMagnet: '向中路盘带倾向', dribbleOffensiveness: '向前盘带倾向',
}

// Scala stores targets as sets and carrier thresholds as a map. Only their contents matter.
function keyOf(value: unknown) {
  return JSON.stringify(value, (key, item) => {
    if (Array.isArray(item)) return ['ids', 'kinds', 'minimums'].includes(key) ? [...item].sort() : item
    if (item && typeof item === 'object') return Object.fromEntries(Object.keys(item).sort().map(k => [k, item[k]]))
    return item
  })
}

// Mirror TacticalDirectives.from for validated, saved versions.
function directives(tactic: Tactic) {
  const rules = new Map<string, Rule>()
  const limits = new Map<string, RunLimit>()
  for (const entry of tactic.entries) {
    for (const rule of entry.rules) {
      rules.set(keyOf([rule.target, rule.instruction, rule.score]), rule)
    }
    for (const limit of entry.runLimits) {
      const key = keyOf([limit.group, limit.kind])
      const previous = limits.get(key)
      if (!previous || limit.maximum < previous.maximum) limits.set(key, limit)
    }
  }
  return { rules, limits }
}

function differences<T>(left: Map<string, T>, right: Map<string, T>, format: (value: T) => string) {
  const lines: string[] = []
  for (const [key, value] of left) {
    const next = right.get(key)
    if (next === undefined) lines.push('移除 ' + format(value))
    else if (keyOf(value) !== keyOf(next)) lines.push(format(value) + ' → ' + format(next))
  }
  for (const [key, value] of right) if (!left.has(key)) lines.push('新增 ' + format(value))
  return lines
}

function byId<T extends { id: string }>(tactic: Tactic, items: T[]) {
  return new Map(items.map(item => [keyOf([tactic.id, item.id]), item]))
}

function entryChanges(from: Tactic, to: Tactic) {
  const left = byId(from, from.entries)
  const right = byId(to, to.entries)
  const lines: string[] = []
  for (const [key, entry] of left) {
    const next = right.get(key)
    if (!next) {
      lines.push('移除「' + entry.name + '」')
      continue
    }
    if (entry.name !== next.name) lines.push('改名「' + entry.name + '」→「' + next.name + '」')
    if (entry.instruction !== next.instruction)
      lines.push('「' + next.name + '」原话改动 · ' + entry.instruction + ' → ' + next.instruction)
    if (keyOf(entry.rules) !== keyOf(next.rules) || keyOf(entry.runLimits) !== keyOf(next.runLimits))
      lines.push('「' + next.name + '」条目内的规则或限额有调整')
  }
  for (const [key, entry] of right) if (!left.has(key)) lines.push('新增「' + entry.name + '」')
  const common = [...left.keys()].filter(key => right.has(key))
  const reordered = [...right.keys()].filter(key => left.has(key))
  if (common.some((key, i) => key !== reordered[i]))
    lines.push('条目顺序调整为 ' + to.entries.map(entry => entry.name).join('、'))
  return lines
}

export function compareTactics(from: Tactic, to: Tactic, roster: Athlete[]) {
  const left = directives(from)
  const right = directives(to)
  const settings = (Object.keys(labels) as (keyof TeamInstructions)[]).flatMap(key => {
    const a = from.instructions[key]
    const b = to.instructions[key]
    return a === b ? [] : [labels[key] + ' · ' + percent.format(a) + ' → ' + percent.format(b)]
  })
  const slot = (s: FormationSlot) => s.id + ' ' + positionLabels[s.position] + ' (' + s.point.x + ', ' + s.point.y + ')'
  return {
    formation: differences(byId(from, from.formation.slots), byId(to, to.formation.slots), slot),
    settings,
    entries: entryChanges(from, to),
    rules: differences(left.rules, right.rules, rule => describe(rule, roster)),
    limits: differences(left.limits, right.limits, limit =>
      targetName(limit.group, roster) + ' · ' + actions[limit.kind] + '最多 ' + limit.maximum + ' 人'),
  }
}
