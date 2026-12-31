import { useState } from 'react'
import { RecommendLineupApi } from '@/apis/matches/RecommendLineupApi'
import { read, useCareer } from '@/layouts/career'
import type { LineupRecommendation } from '@/objects/matches/apiTypes/LineupRecommendation'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { LineupAssignment } from '@/objects/matches/matchplay/lineup/LineupAssignment'
import type { MatchId } from '@/objects/matches/matchplay/MatchId'
import type { Tactic } from '@/objects/tactics/Tactic'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { positionLabels, shirtName, type SquadPlayer } from '@/ui/career/players'
import { Suitability, scoreNote } from '@/ui/career/Suitability'

interface Props {
  matchId: MatchId
  roster: SquadPlayer[]
  tactic: Tactic
  lineup: Lineup
  change: (lineup: Lineup) => void
}

export function LineupAdvice(props: Props) {
  const [open, setOpen] = useState(false)
  return (
    <section aria-label="排阵建议" className="panel mb-4">
      <button type="button" aria-expanded={open} className="flex w-full flex-wrap items-center justify-between gap-2 p-4 text-left"
        onClick={() => setOpen(!open)}>
        <strong>下场排阵建议 · V{props.tactic.version}</strong>
        <span className="text-sm text-accent">{open ? '收起' : '预览建议'}</span>
      </button>
      {open && <Preview {...props} change={next => { props.change(next); setOpen(false) }} />}
    </section>
  )
}

function Preview({ matchId, roster, tactic, lineup, change }: Props) {
  const { at, team: teamId, busy } = useCareer()
  const [pins, setPins] = useState<LineupAssignment[]>([])
  const locked = lineup.starters.filter(s => pins.some(p => s.slotId === p.slotId && s.athleteId === p.athleteId))
  const request = { ...read(at), teamId, matchId, tacticId: tactic.id, tacticVersion: tactic.version, locked }
  const query = useQuery(JSON.stringify(request), () => new RecommendLineupApi(request).send())
  return (
    <div className="space-y-4 px-4 pb-4 text-sm">
      <fieldset>
        <legend className="mb-2 font-bold">锁定草稿中的首发</legend>
        <div className="flex flex-wrap gap-2">
          {lineup.starters.map(s => (
            <label key={s.slotId} className="flex cursor-pointer items-center gap-2 rounded-lg bg-inset px-3 py-2">
              <input type="checkbox" className="accent-accent" checked={locked.includes(s)}
                onChange={e => setPins(e.target.checked ? [...locked, s] : locked.filter(p => p !== s))} />
              {s.slotId} · {shirtName(roster, s.athleteId)}
            </label>
          ))}
        </div>
      </fieldset>
      <QueryView query={query}>{result => (
        <>
          <AdviceList result={result} tactic={tactic} roster={roster} locked={locked} />
          <button type="button" className="primary" disabled={busy || !result.lineup.starters.length}
            onClick={() => change(result.lineup)}>采纳建议，替换首发和替补草稿</button>
        </>
      )}</QueryView>
    </div>
  )
}

export function AdviceList({ result, tactic, roster, locked }: Pick<Props, 'roster' | 'tactic'> & {
  result: LineupRecommendation; locked: LineupAssignment[]
}) {
  const { starters, substitutes } = result.lineup
  return (
    <div className="space-y-3">
      <p className="text-xs text-muted">按当前可用名单优先覆盖更多位置，再比较总分。{scoreNote}</p>
      <div className="grid gap-2 md:grid-cols-2 xl:grid-cols-3">
        {tactic.formation.slots.map(slot => {
          const starter = starters.find(s => s.slotId === slot.id)
          const fit = result.starterFits.find(f => f.athleteId === starter?.athleteId)
          return (
            <div className="rounded-xl bg-inset p-3" key={slot.id}>
              <span className="text-xs text-muted">{slot.id} · {positionLabels[slot.position]}</span>
              {locked.some(s => s.slotId === slot.id) && <span className="ml-2 text-xs text-accent">已锁定</span>}
              <p className="my-1 font-bold">{starter ? shirtName(roster, starter.athleteId) : '空缺，需手动补位'}</p>
              {fit && <Suitability fit={fit} />}
            </div>
          )
        })}
      </div>
      {result.vacancies.length > 0 && <p className="text-amber-300">缺少本位人选 · {result.vacancies.join('、')}</p>}
      <p>替补 {substitutes.length} 人 · {substitutes.map(id => shirtName(roster, id)).join('、') || '暂无可用替补'}</p>
      <p className="text-xs text-muted">替补优先留一名门将，其余按本阵型中的最佳适配分排序。采纳后仍可手动调整，正式报名在比赛中心完成。</p>
    </div>
  )
}
