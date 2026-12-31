import { GetTacticApi } from '@/apis/tactics/GetTacticApi'
import { read } from '@/layouts/career'
import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { Tactic } from '@/objects/tactics/Tactic'
import type { ReadAt } from '@/objects/timeline/ReadAt'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { compareTactics } from '../functions/compareTactics'

interface Props {
  at: ReadAt
  teamId: TeamId
  tactic: Tactic
  roster: Athlete[]
  pair: [number, number]
}

export function TacticComparison({ at, teamId, pair, tactic, roster }: Props) {
  const request = { ...read(at), teamId, tacticId: tactic.id }
  const query = useQuery(JSON.stringify([request, pair]), () => Promise.all(pair.map(version =>
    version === tactic.version ? tactic : new GetTacticApi({ ...request, version }).send())))
  return (
    <>
      <h3 className="mb-3 text-base font-bold">V{pair[0]} → V{pair[1]}</h3>
      <QueryView query={query}>{([from, to]) => {
        const diff = compareTactics(from, to, roster)
        const groups = [
          ['阵型与站位', diff.formation], ['球队参数', diff.settings], ['战术条目', diff.entries],
          ['规则与倾向', diff.rules], ['跑动人数上限', diff.limits],
        ] as const
        if (groups.every(([, lines]) => !lines.length)) return <p className="text-muted">两版战术内容相同。</p>
        return (
          <div className="max-h-80 space-y-3 overflow-auto break-words">
            {groups.map(([title, lines]) => lines.length > 0 && (
              <div key={title}>
                <h4 className="mb-1 text-xs font-bold text-accent">{title}</h4>
                <ul className="space-y-1">{lines.map((line, i) => <li key={i}>{line}</li>)}</ul>
              </div>
            ))}
            {!diff.rules.length && !diff.limits.length && <p className="text-muted">合并后的规则、倾向和人数上限未变。</p>}
          </div>
        )
      }}</QueryView>
    </>
  )
}
