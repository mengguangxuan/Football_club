import type { PlayerPassing } from '../../../../apis/matches/objects/matchPlayerAnalysis'
import type { Athlete } from '../../../../apis/squad/objects/squad'
import { playerName } from '../../functions/football'

export function PassDistribution({ name, passing, roster }: {
  name: string; passing: PlayerPassing; roster: Athlete[]
}) {
  return <figure aria-label="传球去向" className="space-y-3">
    <figcaption className="flex flex-wrap items-baseline justify-between gap-2">
      <span className="font-semibold">{name} · 传球去向</span>
      <span className="text-xs text-muted">成功 {passing.completed} / 已判定 {passing.attempts - passing.unresolved}</span>
    </figcaption>
    {passing.attempts === 0 ? <p className="text-sm text-muted">本场没有传球。</p> : <>
      <ul className="grid gap-y-2">
        {passing.connections.map(({ receiver, count }) => <li key={receiver}
          className="grid grid-cols-[minmax(0,1fr)_minmax(4rem,1fr)_2rem] items-center gap-3 text-sm">
          <span>{playerName(roster, receiver)}</span>
          <span className="h-2 overflow-hidden rounded-full bg-inset">
            <span className="block h-full rounded-full bg-accent" style={{ width: `${100 * count / passing.completed}%` }} />
          </span>
          <span className="text-right tabular-nums">{count}</span>
        </li>)}
      </ul>
      <p className="flex flex-wrap gap-x-5 gap-y-1 text-xs text-muted">
        <span>对手控制 {passing.opponentControl}</span><span>出界 {passing.outOfPlay}</span>
        <span>本人重新控球 {passing.returnedToPasser}</span><span>中断或未判定 {passing.unresolved}</span>
      </p>
    </>}
  </figure>
}
