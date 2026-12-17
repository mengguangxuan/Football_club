import type { TurnoverImpact } from '../../../../apis/matches/objects/matchRelations'
import type { FieldStats, MatchPlayerAnalysis } from '../../../../apis/matches/objects/matchPlayerAnalysis'
import { lossZone, quickShot, rate, ratio, territory } from './metrics'

type Value = string | number | null | undefined

export function Metrics({ rows }: { rows: [string, Value][] }) {
  return <dl className="grid grid-cols-2 gap-2 text-sm md:grid-cols-3">
    {rows.map(([label, value]) => <div key={label} className="rounded-lg border border-line bg-inset px-3 py-2">
      <dt className="text-xs text-muted">{label}</dt>
      <dd className="mt-1 font-semibold tabular-nums">{value ?? '—'}</dd>
    </div>)}
  </dl>
}

export function Breakdown({ field, losses, home, player, shots }: {
  field: FieldStats | null; losses?: TurnoverImpact[] | null; home: boolean; player?: MatchPlayerAnalysis; shots: boolean
}) {
  const p = field?.passing
  const running = player?.movement?.running
  const regions = ['后场', '中场', '前场', '未定位']
  return <div className="space-y-3">
    <Metrics rows={[
      ['触球', field?.touches], ['犯规 / 被犯规', field && field.fouls + ' / ' + field.foulsWon],
      ['黄牌 / 红牌', field && field.yellows + ' / ' + field.reds],
      ['禁区内射门 / 已定位射门', field && field.boxShots + ' / ' + field.locatedShots],
      ['进攻三区触球', field && territory(field)],
      ['左 / 中 / 右路触球', field && [field.finalThirdLeft, field.finalThirdCentre, field.finalThirdRight].join(' / ')],
    ]} />
    {p && <>
      <h4 className="font-semibold">出球与推进</h4>
      <Metrics rows={[
        ['后场成功率', rate(p.defensive)], ['中场成功率', rate(p.middle)], ['前场成功率', rate(p.attacking)],
        ['近身防守下成功率', rate(p.closeOpponent)],
        ['进攻三区出球占比', ratio(p.attacking.attempts, p.defensive.attempts + p.middle.attempts + p.attacking.attempts)],
        ['向前 / 已定位成功传球', p.forward + ' / ' + p.located + ' · ' + ratio(p.forward, p.located)],
        ['渐进传球', p.progressive], ['边路传入禁区', p.wideIntoBox], ['中路传入禁区', p.centralIntoBox],
      ]} />
      <p className="text-xs text-muted">按进攻方向三等分球场，左中右只看进攻三区。成功率括号内为成功数与已判定数。近身样本要求出球同一步有对手距球不超过 2 米。方向只看能定位接球点的成功传球，纵向推进至少 10 米计渐进。禁区宽度以外的出球点计边路。</p>
    </>}
    {losses && <>
      <h4 className="font-semibold">{player ? '最后控球后易主' : '运动战失权'}</h4>
      <Metrics rows={[
        ['总计', losses.length], ['确认传球失权', p && losses.filter(l => l.turnover.lostPass).length],
        ['确认连续带球后易主', p && losses.filter(l => l.afterCarry).length],
        ['传球失权后被射门', p && shots ? losses.filter(l => l.turnover.lostPass && l.shots.length).length : null],
        ['传球失权后丢球', p && losses.filter(l => l.turnover.lostPass && l.goal).length],
        ['后 / 中 / 前 / 未定位', regions.map(r => losses.filter(l => lossZone(l, home) === r).length).join(' / ')],
        ['随后被射门', shots ? losses.filter(l => l.shots.length).length : null],
        ['其中快速被射门', shots ? losses.filter(quickShot).length : null], ['随后丢球', losses.filter(l => l.goal).length],
      ]} />
      <p className="text-xs text-muted">按对方取得控制的位置分区。连续带球要求易主前持续控球位移至少 3 米，排除临近传球和射门。仅追踪紧接着的对方回合，每回合最多计一次，6 个引擎步内射门计快速。最后控球可能包括射门后易主，不能直接认定为个人失误。</p>
    </>}
    {player?.keeperDistribution && <>
      <h4 className="font-semibold">门将组织</h4>
      <Metrics rows={[
        ['出球次数', player.keeperDistribution.attempts], ['成功传出', player.keeperDistribution.completed],
        ['成功传出后本回合形成射门', player.keeperDistribution.shotSequences],
      ]} />
    </>}
    {player && <>
      <h4 className="font-semibold">跑动与体能</h4>
      <Metrics rows={[
        ['结算体能', player.finalFitness], ['运动战采样路程', running && Math.round(running.metres) + ' 米'],
        ['渐进带球', player.movement?.progressiveCarries], ['高强度跑', running?.highIntensityRuns],
        ['冲刺 · 上 / 下半场', running && running.sprintsFirstHalf + ' / ' + running.sprintsSecondHalf],
        ['加速 / 减速', running && running.accelerations + ' / ' + running.decelerations],
      ]} />
      <p className="text-xs text-muted">体能按开赛值与本场结算规则计算。连续控球向前至少 10 米计一次带球推进。跑动按引擎实际时间和运动战采样估算，速度上穿 5.5 / 7 米每秒计高强度跑 / 冲刺，加减速阈值为 ±3 m/s²。压缩赛时的采样路程不能直接与现实 90 分钟跑量比较。</p>
    </>}
  </div>
}
