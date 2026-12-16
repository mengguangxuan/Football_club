import type { MatchPlayerAnalysis, TeamAnalysis } from '../../../../apis/matches/objects/matchPlayerAnalysis'
import type { Athlete } from '../../../../apis/squad/objects/squad'
import { matchClockLabel, playerName } from '../../functions/football'
import { Pitch } from '../Visuals'
import { Breakdown, Metrics } from './Breakdown'
import { lossZone, teamTotal } from './metrics'

export function TeamReview({ team, players, roster, home, shots }: {
  team: TeamAnalysis; players: MatchPlayerAnalysis[]; roster: Athlete[]; home: boolean; shots: boolean
}) {
  const points = team.recoveries
  const high = points?.filter(p => home ? p.x > 50 : p.x < 50)
  const press = team.highPress
  const stops = press && press.fouls + press.interceptions
  const shooter = players.filter(p => p.recordedShots).sort((a, b) => (b.recordedShots ?? 0) - (a.recordedShots ?? 0))[0]
  const creator = players.filter(p => p.keyPasses).sort((a, b) => (b.keyPasses ?? 0) - (a.keyPasses ?? 0))[0]
  const links = players.flatMap((p, i) => (p.passing?.connections ?? []).flatMap(c => {
    const j = players.findIndex(q => q.athleteId === c.receiver)
    const a = p.movement?.average
    const b = players[j]?.movement?.average
    return a && b ? [{ a, b, i, j, count: c.count }] : []
  })).sort((a, b) => b.count - a.count)
  const dangerous = team.losses?.filter(l => l.shots.length || l.goal)
  return <div className="space-y-4">
    <div className="grid items-start gap-4 lg:grid-cols-2">
      <figure className="space-y-2">
        <figcaption className="font-semibold">平均站位与传球网络 · {home ? '向右进攻 →' : '← 向左进攻'}</figcaption>
        {players.some(p => p.movement) ? <Pitch markers={[]} overlay={<>
          <svg className="absolute inset-0 size-full" viewBox="0 0 100 100" preserveAspectRatio="none">
            {links.map(l => <line key={l.i + '-' + l.j} x1={l.a.x} y1={l.a.y} x2={l.b.x} y2={l.b.y}
              stroke="#c4f4d0" strokeOpacity=".6" strokeWidth={0.25 + 1.5 * l.count / links[0].count} />)}
          </svg>
          {players.map((p, i) => p.movement && <b key={p.athleteId}
            className="absolute z-10 grid size-5 -translate-1/2 place-items-center rounded-full bg-accent text-xs text-ink"
            style={{ left: p.movement.average.x + '%', top: p.movement.average.y + '%' }}>{i + 1}</b>)}
        </>} /> : <p>缺少完整站位记录</p>}
        <p className="text-xs text-muted">线越粗，传球成功次数越多。{links[0] && '最常见线路为 ' + playerName(roster, players[links[0].i].athleteId) + ' → ' + playerName(roster, players[links[0].j].athleteId) + '，共 ' + links[0].count + ' 次。'}</p>
        <details className="text-xs text-muted"><summary className="cursor-pointer">站位编号与球员</summary>
          <p>{players.map((p, i) => (i + 1) + ' ' + playerName(roster, p.athleteId)).join(' · ')}</p></details>
      </figure>
      <figure className="space-y-2">
        <figcaption className="font-semibold">夺回球权位置</figcaption>
        {points ? <Pitch markers={[]} overlay={points.map((p, i) => <span key={i}
          className={'absolute size-2 -translate-1/2 rounded-full ring-1 ring-black/40 ' + (high?.includes(p) ? 'bg-amber-300' : 'bg-white')}
          style={{ left: p.x + '%', top: p.y + '%' }} />)} /> : <p>未记录夺回位置</p>}
        <p className="text-xs text-muted">金色为对方半场。只标记同一步触球或随后连续控球的首个位置样本。</p>
      </figure>
    </div>
    <Metrics rows={[
      ['射门最多', shooter && playerName(roster, shooter.athleteId) + ' · ' + shooter.recordedShots],
      ['关键传球最多', creator && playerName(roster, creator.athleteId) + ' · ' + creator.keyPasses],
      ['渐进带球', teamTotal(players, p => p.movement?.progressiveCarries ?? null)],
      ['对方半场夺回 / 已定位 / 总计', points && high?.length + ' / ' + points.length + ' / ' + (teamTotal(players, p => p.recoveries) ?? '—')],
      ['平均防线高度 · 本方底线起', team.defensiveLine != null ? team.defensiveLine.toFixed(1) + '%' : null],
      ['前场对手传球 / 拦截与犯规', press && stops ? (press.opponentPasses / stops).toFixed(1) : null],
    ]} />
    <p className="text-xs text-muted">防线按运动战中后卫与边后卫的平均纵向站位计算。压迫比取靠近对方球门的 60% 区域，对手传球除以本方已确认拦截和犯规数，缺少抢断，不能与标准 PPDA 直接比较。</p>
    <Breakdown field={team.field} losses={team.losses} home={home} shots={shots} />
    {!!dangerous?.length && <details className="rounded-xl border border-line p-3 text-sm">
      <summary className="cursor-pointer">查看失权后被射门或丢球的 {dangerous.length} 个回合</summary>
      {dangerous.map(l => <p className="mt-2 border-t border-line pt-2" key={l.turnover.after.startStep}>
        {lossZone(l, home)} · {playerName(roster, l.turnover.before.lastController)} {l.turnover.lostPass ? '传球失权' : l.afterCarry ? '连续带球后易主' : '最后控球'}
        {' → '}{playerName(roster, l.turnover.after.firstController)} 取得球权 · {l.shots.map(s => matchClockLabel(s.clock) + ' 射门').join('、')}
        {l.goal && ' ' + matchClockLabel(l.goal.clock) + ' 丢球'}
      </p>)}
    </details>}
  </div>
}
