import { useState } from 'react'
import { FindMatchPlanUsesApi, type FindMatchPlanUsesRequest } from '@/apis/matches/FindMatchPlanUsesApi'
import { GetTeamsApi } from '@/apis/squad/GetTeamsApi'
import { read } from '@/layouts/career'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { TacticId } from '@/objects/tactics/TacticId'
import type { ReadAt } from '@/objects/timeline/ReadAt'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { kickoffRange } from '../functions/kickoffRange'
import { MatchUseList } from './MatchUseList'

interface Props {
  at: ReadAt
  teamId: TeamId
  tacticId: TacticId
  pair: [number, number]
}

export function MatchPlanUses({ at, teamId, tacticId, pair }: Props) {
  const [open, setOpen] = useState(false)
  const [scope, setScope] = useState<'both' | 0 | 1>('both')
  const [start, setStart] = useState('')
  const [end, setEnd] = useState('')
  const range = kickoffRange(start, end)
  const selected = scope === 'both' ? [...new Set(pair)].sort((a, b) => a - b) : [pair[scope]]
  const versions = selected.map(version => ({ tacticId, version }))
  return (
    <section className="rounded-xl border border-line" aria-label="比赛使用记录">
      <button type="button" className="flex w-full flex-wrap items-center justify-between gap-2 p-4 text-left"
        aria-expanded={open} onClick={() => setOpen(!open)}>
        <span className="font-bold">比赛使用记录 · {versions.map(v => 'V' + v.version).join('、')}</span>
        <span className="text-xs text-accent">{open ? '收起' : '查看场次'}</span>
      </button>
      {open && (
        <div className="space-y-3 px-4 pb-4">
          {pair[0] !== pair[1] && (
            <div role="group" aria-label="查询版本" className="flex flex-wrap gap-1">
              {(['both', 0, 1] as const).map(option => (
                <button type="button" key={option} aria-pressed={scope === option} onClick={() => setScope(option)}
                  className="rounded-lg px-3 py-1.5 text-xs font-bold text-muted hover:text-white aria-pressed:bg-accent aria-pressed:text-ink">
                  {option === 'both' ? '两版合查' : '仅 V' + pair[option]}
                </button>
              ))}
            </div>
          )}
          <div className="flex flex-wrap items-end gap-2 text-xs text-muted">
            <label>开球日期从
              <input type="date" className="field mt-1" value={start} onChange={e => setStart(e.target.value)} />
            </label>
            <label>至（含当天）
              <input type="date" className="field mt-1" value={end} onChange={e => setEnd(e.target.value)} />
            </label>
            {(start || end) && <button type="button" className="secondary" onClick={() => { setStart(''); setEnd('') }}>全部日期</button>}
          </div>
          {range ? <Results request={{ ...read(at), teamId, versions, ...range }} /> :
            <p role="alert">请检查日期，结束日期不能早于开始日期。</p>}
        </div>
      )}
    </section>
  )
}

function Results({ request }: { request: FindMatchPlanUsesRequest }) {
  const { worldId, revision, teamId } = request
  const teams = useQuery(JSON.stringify([worldId, revision]), () => new GetTeamsApi({ worldId, revision }).send())
  const uses = useQuery(JSON.stringify(request), () => new FindMatchPlanUsesApi(request).send())
  return (
    <QueryView query={uses}>{rows => rows.length ?
      <QueryView query={teams}>{names => <MatchUseList rows={rows} teamId={teamId} teams={names} />}</QueryView> :
      <p className="text-muted">所选版本在这段时间内没有报名、待确认或生效记录。</p>}
    </QueryView>
  )
}
