import { useMemo } from 'react'
import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import type { MatchFrame } from '@/objects/matches/matchplay/field/MatchFrame'
import { goalImpact, scoreAt } from '../functions/scoring'
import { clockText } from '../functions/watch'

export function useScoring(detail: DetailedMatch, home: string, ms: number, frames: MatchFrame[], outcomes?: Map<string, string>) {
  const { score, last } = scoreAt(detail, home, ms)
  const goal = last?.goal && ms - last.ms <= 5500 ? last : undefined
  const impact = useMemo(() => goal && goalImpact(frames, goal.ms, goal.team === home),
    [frames, goal?.ms, goal?.team, home])
  const outcome = last && outcomes?.get(last.ms + '/' + last.shooter)
  const notice = last && ms - last.ms <= 5500 && (!last.goal || impact) ? (
    <div role="status" className="pointer-events-none absolute inset-x-0 top-[7%] z-30 flex justify-center">
      <div className={'rounded-xl border px-4 py-2 text-center text-sm font-bold shadow-xl ' +
        (last.goal ? 'border-white/60 bg-accent text-ink' : 'border-white/25 bg-[#102823]/95 text-white')}>
        <span className="mr-2 tabular-nums">{clockText(last.ms)}</span>
        {last.goal ? '进球！' : '射门 · '}{last.team === home ? '主队' : '客队'} {last.name}
        <span className="ml-2 tabular-nums">{last.goal ? score : outcome || '比分暂未改变'}</span>
      </div>
    </div>
  ) : null
  return { score, notice, impact }
}
