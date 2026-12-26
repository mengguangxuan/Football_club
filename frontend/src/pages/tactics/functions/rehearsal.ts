import type { Scene } from '@/objects/tactics/apiTypes/Scene'
import type { Action, Instruction } from '@/objects/tactics/directives/CoachTactic'

export function actionOf(i: Instruction): Action {
  if ('WithBall' in i) return i.WithBall.action
  if ('Defend' in i) return i.Defend.action
  const a = i.Support.action
  return 'Run' in a ? a.Run.kind : 'StayWide'
}

export function holderOf(scene: Scene) {
  const p = scene.possession
  return 'Ours' in p && 'Player' in p.Ours.holder ? p.Ours.holder.Player.id : null
}

export function sceneLabels(scene: Scene, name: (id: string) => string) {
  const { possession: p, score, ballLane } = scene
  const holder = holderOf(scene)
  const phase = 'Ours' in p ? p.Ours.phase : 'Theirs' in p ? p.Theirs.phase : null
  const when = phase === 'Transition' ? '转换' : phase === 'Settled' ? '阵地' : ''
  const play = 'Ours' in p ? when + '进攻' : 'Theirs' in p ? when + '防守' : 'Disputed' in p ? '争抢中' : '球权未知'
  const who = holder ? name(holder) + ' 持球' : 'Ours' in p ? ('InFlight' in p.Ours.holder ? '传球在途' : '持球人未知')
    : 'Theirs' in p ? (p.Theirs.confirmedHolder == null ? '持球人未知' : p.Theirs.confirmedHolder ? '对方持球' : '无人持球') : null
  return [play, who, score && { Leading: '领先', Level: '平局', Trailing: '落后' }[score],
    ballLane && { Left: '左路', Centre: '中路', Right: '右路' }[ballLane]].filter(Boolean)
}
