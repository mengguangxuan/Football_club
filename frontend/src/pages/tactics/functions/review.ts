import type { TacticProblem } from '@/objects/tactics/apiTypes/TacticPreview'
import type { SituationPreview } from '@/objects/tactics/apiTypes/SituationPreview'
import type { Action, CoachTactic, Rule, Target } from '@/objects/tactics/directives/CoachTactic'
import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { MatchPlanPreview } from '@/objects/matches/apiTypes/MatchPlanPreview'
import { abilityLabels } from '@/ui/career/abilityLabels'
import { playerName, positionLabels } from '@/ui/career/players'

export const actions: Record<Action, string> = {
  Cross: '传中', SwitchPlay: '转移', Dribble: '盘带', ThroughBall: '直塞',
  StayWide: '拉开宽度', Overlap: '套边前插', DropDeep: '回撤接应', RunInBehind: '打身后', Press: '逼抢',
}

export function reviewProblems(problems: TacticProblem[], entries: CoachTactic[]) {
  const title = (id: string) => entries.find((e) => e.id === id)?.name ?? id
  return problems.map((problem) => {
    if ('ConflictingRules' in problem) {
      const { first, second } = problem.ConflictingRules
      return `「${title(first.entryId)}」第 ${first.index + 1} 条和「${title(second.entryId)}」第 ${second.index + 1} 条倾向冲突。`
    }
    if ('UnresolvedPlayers' in problem) return '有球员无法识别，请核对名单。'
    if ('UnknownPosition' in problem) return '指令引用的位置已不存在。'
    if ('TooManyDirectives' in problem) return '规则或人数限制超过上限。'
    return '请检查战术条目和阵型位置。'
  }).join(' ')
}

export function targetName(target: Target, roster: Athlete[]) {
  if ('Players' in target) return target.Players.ids.map((id) => playerName(roster, id)).join('、')
  if ('Positions' in target) return target.Positions.kinds.map((p) => positionLabels[p]).join('、')
  if ('FormationPositions' in target) return '位置 ' + target.FormationPositions.ids.join('、')
  return '全队'
}

const attributes = new Map(Object.entries(abilityLabels).map(([key, label]) =>
  [key.split('_')[1], label.replace('*', '')]))
const attributeName = (key: string) => attributes.get(key === 'Dribbling' ? 'dribble' : key.toLowerCase()) ?? key

const reasonLabels: Record<string, string> = {
  distance: '离球距离', side: '强弱侧', score: '比分', phase: '攻防阶段',
  possession: '球权', holder: '持球人', carrier: '持球队友或其能力',
}

function prohibited(result: SituationPreview, player: string, action: Action) {
  return result.constraints.some((c) => c.prohibited && c.limit.kind === action && c.members.includes(player))
}

// Only show actions with a resolved tendency. A rule can match and still be overridden or blocked.
export function playerAdvice(result: SituationPreview, player: string) {
  return result.preferences.flatMap((p) => {
    if (p.player !== player || p.tendency === null || prohibited(result, player, p.action)) return []
    const sign = { Often: '↑', Rarely: '↓', Balanced: '＝' }[p.tendency]
    return [sign + actions[p.action]]
  })
}

export function situationSummary(result: SituationPreview, roster: Athlete[]) {
  return result.evaluations.map((r) => {
    const detail = r.reasons.map((key) => reasonLabels[key] ?? key).join('、')
    const status = { Matched: '条件满足', Missed: '条件不满足', Unknown: '信息不足' }[r.status]
    const preference = result.preferences.find((p) => p.player === r.player && p.action === r.action)
    const overridden = preference?.overridden.some((ref) =>
      ref.entryId === r.rule.entryId && ref.index === r.rule.index)
    const blocked = prohibited(result, r.player, r.action)
    const outcome = r.status === 'Matched' && (overridden ? '已被其他规则覆盖'
      : preference?.tendency == null ? '最终倾向待定'
      : !blocked && { Often: '增加倾向', Rarely: '减少倾向', Balanced: '正常倾向' }[preference.tendency])
    return [playerName(roster, r.player), actions[r.action], status, detail, outcome, blocked && '限额禁止启动']
      .filter(Boolean).join(' · ')
  })
}

export function assignmentSummary(item: MatchPlanPreview['assignments'][number], entries: CoachTactic[], roster: Athlete[]) {
  const row = 'Executor' in item ? item.Executor : 'Carrier' in item ? item.Carrier : item.RunGroup
  const ref = 'rule' in row ? row.rule : row.limit
  const entry = entries.find((e) => e.id === ref.entryId)
  const role = 'Executor' in item ? '执行' : 'Carrier' in item ? '持球' : '限额组'
  const who = (id: string) => playerName(roster, id)
  const people = row.candidates.eligible.map((p) => who(p.athleteId)).join('、')
  const reasons = row.candidates.unavailable.map((gap) => {
    if ('NotRegistered' in gap) return who(gap.NotRegistered.player) + '未报名'
    if ('Substitute' in gap) return who(gap.Substitute.player) + '是替补'
    if ('Withdrawn' in gap) return who(gap.Withdrawn.player) + '已换下'
    if ('Dismissed' in gap) return who(gap.Dismissed.player) + '已被罚下'
    if ('Vacant' in gap) return gap.Vacant.position + ' 空缺'
    if ('AbsentKind' in gap) return '阵型中没有' + positionLabels[gap.AbsentKind.kind]
    return who(gap.KeeperExcluded.player) + '是门将，不能执行该任务'
  })
  if ('Carrier' in item) {
    for (const s of item.Carrier.shortfalls) {
      reasons.push(who(s.player) + '的' + attributeName(s.attribute) + ' ' + s.actual + '，要求至少 ' + s.required)
    }
  }
  return [entry?.name ?? ref.entryId, role + ' ' + (ref.index + 1), people || '暂无合格人选', ...reasons].join(' · ')
}

export function describe(rule: Rule, roster: Athlete[]) {
  const i = rule.instruction
  const movement = 'Support' in i ? i.Support.action : undefined
  const action: Action = 'WithBall' in i ? i.WithBall.action : 'Defend' in i ? 'Press'
    : movement && 'Run' in movement ? movement.Run.kind : 'StayWide'
  const when = 'Support' in i ? i.Support.when : 'Defend' in i ? i.Defend.when : undefined
  const phase = 'WithBall' in i ? i.WithBall.phase : when?.phase
  const carrier = 'Support' in i && i.Support.when.carrier
  const conditions = [
    rule.score && { Leading: '领先', Level: '持平', Trailing: '落后' }[rule.score],
    phase && ('Defend' in i ? (phase === 'Transition' ? '转换防守' : '阵地防守')
      : (phase === 'Transition' ? '转换进攻' : '阵地进攻')),
    when?.self.side && (when.self.side === 'Strong' ? '强侧' : '弱侧'),
    when?.self.within != null && '离球 ≤ ' + when.self.within + ' 米',
    carrier && targetName(carrier.who, roster) + '持球',
    carrier && carrier.minimums.map(([k, v]) => attributeName(k) + ' ≥ ' + v).join('、'),
  ].filter(Boolean)
  const tendency = { Often: '多', Balanced: '正常', Rarely: '少' }[rule.tendency]
  return [...conditions, targetName(rule.target, roster) + ' · ' + tendency + actions[action]].join('，')
}

export function entryLines(entry: Pick<CoachTactic, 'rules' | 'runLimits'>, roster: Athlete[]) {
  return [
    ...entry.rules.map((r) => describe(r, roster)),
    ...entry.runLimits.map((l) => targetName(l.group, roster) + ' · ' + actions[l.kind] + '最多 ' + l.maximum + ' 人'),
  ]
}
