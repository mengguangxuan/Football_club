import { useMatchCommands } from '../hooks/useMatchCommands'
import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import { useCareer } from '@/layouts/career'
import { plans, selection } from '../functions/plans'
import { PlanChanges } from '@/pages/matchCentre/components/PlanChanges'

export function Touchline({
  detail,
  matchId,
  record,
  toggle,
  watch,
}: {
  detail: DetailedMatch
  matchId: string
  record: boolean
  toggle: () => void
  watch: () => void
}) {
  const { busy, team } = useCareer()
  const state = plans(detail, team)
  const { current, pending, used, reserved } = state
  const { change, advance } = useMatchCommands(matchId, detail, record)
  return (
    <section className="panel space-y-4 p-5">
      <h3>
        临场指挥 · 生效战术 v{current.tactic.version} · 已换 {used}/5
      </h3>
      {detail.windowId != null && (
        <p className="text-accent">
          暂停窗口 {detail.windowId} {detail.restart}，继续比赛将确认调整。
        </p>
      )}
      {pending && (
        <div>
          待执行 v{pending.tactic.version} · 待换上 {reserved} 人
          <button
            className="secondary ml-2"
            disabled={busy}
            onClick={() =>
              change(
                selection(current.tactic, {
                  ...current.lineup,
                  starters: plans({ ...detail, pending: [] }, team).starters,
                }),
              )
            }
          >
            撤销调整
          </button>
        </div>
      )}
      <div className="flex flex-wrap items-center gap-3">
        <button className="primary" disabled={busy} onClick={() => watch()}>
          {detail.windowId != null ? '确认并继续观看' : '连续观看'}
        </button>
        <small className="text-muted">自动记录画面，每次最多推进 1 分钟，死球和中场自动停下。</small>
      </div>
      <div className="flex flex-wrap items-center gap-3">
        <label>
          <input type="checkbox" checked={record} disabled={busy} onChange={toggle} /> 手动推进时记录回放
        </label>
        <button
          className="secondary"
          disabled={busy}
          onClick={() => advance(Math.min(5400000, detail.clock.matchTimeMs + 300000))}
        >
          推进 5 分钟
        </button>
        <button className="secondary" disabled={busy} onClick={() => advance(5400000, true)}>
          到下一次死球
        </button>
        <button className="primary" disabled={busy} onClick={() => advance(5400000)}>
          {detail.windowId != null ? '确认并继续' : '推进到阶段结束'}
        </button>
      </div>
      <PlanChanges detail={detail} state={state} change={change} />
    </section>
  )
}
