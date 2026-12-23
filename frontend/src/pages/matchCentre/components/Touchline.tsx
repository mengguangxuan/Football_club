import { AdvanceMatchApi } from '@/apis/matches/AdvanceMatchApi'
import { ChangeMatchPlanApi } from '@/apis/matches/ChangeMatchPlanApi'
import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import { GetTeamTacticsApi } from '@/apis/matches/GetTeamTacticsApi'
import type { MatchSelection } from '@/objects/matches/matchplay/lineup/MatchSelection'
import { useState } from 'react'
import { read, useCareer } from '@/layouts/career'
import { useQuery, QueryView } from '@/system/api/useQuery'
import { playerName } from '@/ui/career/players'
import { adjust, plans, selection } from '../functions/plans'

export function Touchline({
  detail,
  matchId,
  record,
  toggle,
}: {
  detail: DetailedMatch
  matchId: string
  record: boolean
  toggle: () => void
}) {
  const { at, run, busy, team } = useCareer()
  const [out, setOut] = useState(''),
    [into, setInto] = useState('')
  const { current, plan, pending, starters, substitutes, used, reserved } = plans(detail, team)
  const name = (id: string) => playerName(detail.participants, id)
  function fitness(id: string) {
    const value = detail.playerStates.find((p) => p.athleteId === id)?.fitness
    return value == null ? '' : ' · ' + Math.round(value * 100) + '%'
  }
  const query = useQuery(JSON.stringify([team, at]), () =>
    new GetTeamTacticsApi({ ...read(at), teamId: team }).send(),
  )
  function change(next: MatchSelection) {
    return run(
      (send) => send((write) => new ChangeMatchPlanApi({ write, matchId, teamId: team, selection: next })),
      '比赛方案已提交',
    )
  }
  function advance(targetMs: number, stopAtRestart = false) {
    return run(
      (send) =>
        send(
          (write) =>
            new AdvanceMatchApi({
              write,
              matchId,
              targetMs,
              stopAtRestart,
              recordPlayback: record,
              confirmWindow: detail.windowId ?? undefined,
            }),
        ),
      '比赛已推进',
    )
  }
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
        <label>
          <input type="checkbox" checked={record} disabled={busy} onChange={toggle} /> 记录接下来的回放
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
      <div className="flex flex-wrap items-center gap-2">
        <select className="field" aria-label="换下" value={out} onChange={(e) => setOut(e.target.value)}>
          <option value="">换下球员</option>
          {starters.map(({ athleteId: id }) => (
            <option key={id} value={id}>
              {name(id)}
              {fitness(id)}
            </option>
          ))}
        </select>
        <select className="field" aria-label="换上" value={into} onChange={(e) => setInto(e.target.value)}>
          <option value="">换上球员</option>
          {substitutes.map((id) => (
            <option key={id} value={id}>
              {name(id)}
            </option>
          ))}
        </select>
        <button
          className="secondary"
          disabled={busy || !out || !into || used + reserved >= 5}
          onClick={() => change(adjust(plan, plan.tactic, starters, substitutes, out, into))}
        >
          提交换人
        </button>
        <a className="secondary" href="#/tactics">
          编辑战术
        </a>
        <QueryView query={query}>
          {(list) =>
            list.map((t) => (
              <button
                className="secondary"
                key={t.id}
                disabled={busy || (t.id === plan.tactic.id && t.version === plan.tactic.version)}
                onClick={() => change(adjust(plan, t, starters, substitutes))}
              >
                应用 {t.id} v{t.version}
              </button>
            ))
          }
        </QueryView>
      </div>
    </section>
  )
}
