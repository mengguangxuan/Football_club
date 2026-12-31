import { useState } from 'react'
import { GetCoachesApi } from '@/apis/squad/GetCoachesApi'
import { GetTacticHistoryApi } from '@/apis/tactics/GetTacticHistoryApi'
import { read, useCareer } from '@/layouts/career'
import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Coach } from '@/objects/squad/coach/Coach'
import type { TacticHistoryPage } from '@/objects/tactics/apiTypes/TacticHistoryPage'
import type { Tactic } from '@/objects/tactics/Tactic'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { TacticComparison } from './TacticComparison'
import { MatchPlanUses } from './MatchPlanUses'

type Props = { tactic: Tactic; roster: Athlete[] }
type Pair = [number, number]
const limit = 5

export function TacticHistory({ tactic, roster }: Props) {
  const { at, team: teamId } = useCareer()
  const request = { ...read(at), teamId, tacticId: tactic.id, limit }
  const query = useQuery(JSON.stringify(request), () => Promise.all([
    new GetTacticHistoryApi(request).send(),
    new GetCoachesApi(read(at)).send(),
  ]))
  return (
    <section className="panel mb-5" aria-label="版本历史">
      <PanelHeader title="版本历史" description="选取已保存的战术，比较改动并查看比赛使用记录。当前草稿会保留。" />
      <div className="px-5 pb-5 text-sm">
        <QueryView query={query}>{([first, coaches]) => first.entries.length
          ? <HistoryBrowser first={first} coaches={coaches} tactic={tactic} roster={roster} />
          : <p className="text-muted">当前没有可见的战术版本。</p>}
        </QueryView>
      </div>
    </section>
  )
}

function HistoryBrowser({ first, coaches, tactic, roster }: Props & { first: TacticHistoryPage; coaches: Coach[] }) {
  const { team: teamId } = useCareer()
  const [cursors, setCursors] = useState<number[]>([])
  const [pair, select] = useState<Pair>([first.entries[1]?.version ?? tactic.version, tactic.version])
  const beforeVersion = cursors.at(-1)
  const request = { ...read(first.at), teamId, tacticId: tactic.id }
  const page = useQuery(JSON.stringify([request, beforeVersion]), () => beforeVersion === undefined
    ? Promise.resolve(first)
    : new GetTacticHistoryApi({ ...request, beforeVersion, limit }).send())
  function choose(side: number, version: number) {
    const [a, b] = pair
    if (pair[1 - side] === version) select([b, a])
    else select(side === 0 ? [version, b] : [a, version])
  }

  return (
    <div className="grid items-start gap-5 lg:grid-cols-[minmax(19rem,2fr)_minmax(0,3fr)]">
      <div>
        <QueryView query={page}>{({ entries, nextBeforeVersion }) => (
          <>
            <div className="grid grid-cols-[1fr_3rem_3rem] items-center text-center text-xs text-muted">
              <span className="text-left">保存记录 · 第 {cursors.length + 1} 页</span>
              <span>从</span><span>到</span>
            </div>
            {entries.map(({ version, revision, coachId }) => (
              <div key={version} className="grid grid-cols-[minmax(0,1fr)_3rem_3rem] items-center border-b border-line py-2">
                <div className="break-words">
                  <strong className={pair.includes(version) ? 'text-accent' : ''}>V{version}</strong>
                  <span className="ml-2 text-xs text-muted">生涯版本 {revision}</span>
                  <p className="text-xs text-muted">{coachId === null ? '开局默认' : coaches.find(c => c.id === coachId)?.name ?? coachId}</p>
                </div>
                {['从', '到'].map((label, side) => (
                  <label className="grid h-10 cursor-pointer place-items-center" key={label}>
                    <input type="radio" name={'history-' + side} className="size-4 accent-accent"
                      aria-label={label + ' V' + version} checked={pair[side] === version} onChange={() => choose(side, version)} />
                  </label>
                ))}
              </div>
            ))}
            <div className="mt-3 flex justify-between gap-2">
              <button type="button" className="secondary" disabled={!cursors.length}
                onClick={() => setCursors(cursors.slice(0, -1))}>较新版本</button>
              <button type="button" className="secondary" disabled={nextBeforeVersion === null}
                onClick={() => nextBeforeVersion !== null && setCursors([...cursors, nextBeforeVersion])}>更早版本</button>
            </div>
          </>
        )}</QueryView>
      </div>
      <div className="min-w-0 space-y-3">
        <div className="rounded-xl bg-inset p-4" aria-live="polite">
          {pair[0] === pair[1] ? <p className="text-muted">当前只有 V{pair[0]}，保存新版后即可比较。</p> :
            <TacticComparison pair={pair} at={first.at} teamId={teamId} tactic={tactic} roster={roster} />}
        </div>
        <MatchPlanUses at={first.at} teamId={teamId} tacticId={tactic.id} pair={pair} />
      </div>
    </div>
  )
}
