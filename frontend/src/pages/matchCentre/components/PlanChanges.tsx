import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import { GetTeamTacticsApi } from '@/apis/tactics/GetTeamTacticsApi'
import type { MatchSelection } from '@/objects/matches/matchplay/lineup/MatchSelection'
import { useState } from 'react'
import { read, useCareer } from '@/layouts/career'
import { useQuery, QueryView } from '@/system/api/useQuery'
import { playerName } from '@/ui/career/players'
import { adjust, plans } from '../functions/plans'

export function PlanChanges({
  detail,
  state,
  change,
}: {
  detail: DetailedMatch
  state: ReturnType<typeof plans>
  change: (selection: MatchSelection) => void
}) {
  const { at, team, busy } = useCareer()
  const { plan, starters, substitutes, used, reserved } = state
  const [out, setOut] = useState(''),
    [into, setInto] = useState('')
  const name = (id: string) => playerName(detail.participants, id)
  function fitness(id: string) {
    const value = detail.playerStates.find((p) => p.athleteId === id)?.fitness
    return value == null ? '' : ' · ' + Math.round(value * 100) + '%'
  }
  const query = useQuery(JSON.stringify([team, at]), () =>
    new GetTeamTacticsApi({ ...read(at), teamId: team }).send(),
  )
  return (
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
  )
}
