import { throughBalls } from './throughBalls'
import { display, group, numberOf, type Review } from './readReport'
import { crossRate, passRate, percentage, rate } from './metrics'

export function comparison({ sides }: Review) {
  const teams = sides.map(({ team, movement }, i) => {
    const passing = group(team.passing)
    const shooting = group(team.shooting)
    const defense = group(team.defense)
    const discipline = group(team.discipline)
    const held = numberOf(shooting.held)
    const parried = numberOf(shooting.parried)
    const completed = numberOf(passing.completed)
    const failed = numberOf(passing.failed)
    return {
      team,
      movement,
      through: throughBalls(movement),
      passing,
      shooting,
      defense,
      discipline,
      saves: held === undefined || parried === undefined ? undefined : held + parried,
      possession: rate(team.controlledMs, sides[1 - i].team.controlledMs),
      resolved: completed === undefined || failed === undefined ? undefined : completed + failed,
      crosses: group(group(team.passContext).crosses),
    }
  })
  function metric(label: string, get: (side: (typeof teams)[number]) => unknown, percent = false) {
    const values = teams.map((side) => numberOf(get(side)))
    const scale = percent ? 100 : Math.max(...values.map((v) => v ?? 0))
    const widths = values.map((v) => (scale && v !== undefined ? (100 * v) / scale : 0))
    return {
      label,
      widths,
      texts: values.map((v) => (percent ? percentage(v) : display(v))),
    }
  }
  return {
    全场统计: [
      metric('控球率', (t) => t.possession, true),
      metric('射门', (t) => t.team.shots),
      metric('射正', (t) => t.shooting.onTarget),
      metric('传球成功率', (t) => passRate(t.team), true),
      metric('关键传球', (t) => t.passing.keyPasses),
      metric('门将扑救', (t) => t.saves),
      metric('角球', (t) => t.team.cornersAwarded),
      metric('活球失权', (t) => t.team.openPlayTurnovers),
    ],
    进攻与传球: [
      metric('助攻', (t) => t.passing.assists),
      metric('禁区内射门', (t) => t.shooting.insideBox),
      metric('射门被封堵', (t) => t.shooting.blocked),
      metric('中框', (t) => t.shooting.woodwork),
      metric('成功传球', (t) => t.passing.completed),
      metric('已判定传球', (t) => t.resolved),
      metric('未决传球', (t) => t.passing.unresolved),
      metric('传入进攻三区', (t) => t.passing.finalThirdEntries),
      metric('传入禁区', (t) => t.passing.boxEntries),
      metric('直塞尝试', (t) => t.through?.attempts.length),
      metric('直塞成功', (t) => t.through?.completed),
      metric('直塞成功率', (t) => t.through?.success, true),
      metric('传中', (t) => t.crosses.attempts),
      metric('传中成功率', (t) => crossRate(t.team), true),
      metric('反击', (t) => t.movement.counterAttacks),
      metric('乌龙获益', (t) => t.team.ownGoalsFor),
      metric('无法归属进球', (t) => t.team.uncreditedGoals),
    ],
    防守与纪律: [
      metric('抢断', (t) => t.defense.tackles),
      metric('拦截', (t) => t.defense.interceptions),
      metric('解围', (t) => t.defense.clearances),
      metric('封堵', (t) => t.shooting.blocks),
      metric('地面对抗成功率', (t) => rate(t.defense.won, t.defense.lost), true),
      metric('争顶成功率', (t) => rate(t.defense.aerialWon, t.defense.aerialLost), true),
      metric('犯规', (t) => t.discipline.foulsCommitted),
      metric('越位', (t) => t.discipline.offsides),
      metric('黄牌', (t) => t.discipline.yellowCards),
      metric('罚下', (t) => t.discipline.dismissals),
      metric('直红', (t) => t.discipline.straightReds),
    ],
  }
}
