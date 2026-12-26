import type { MatchFrame } from '@/objects/matches/matchplay/field/MatchFrame'
import type { Props as SegmentProps } from './LiveSegment'
import { Timeline } from '@/ui/career/Timeline'
import { live, teamName } from '@/ui/career/matches'
import { clockText } from '../functions/watch'
import { useSegmentClock } from '../hooks/useSegmentClock'
import { LivePitch } from './LivePitch'

export function Viewer({
  game,
  detail,
  teams,
  segment,
  speed,
  setSpeed,
  watch,
  stop,
  frames,
}: SegmentProps & { frames: MatchFrame[] }) {
  const end = detail.clock.matchTimeMs
  const finish = detail.windowId != null || !live(game) ? stop : () => watch(frames.at(-1))
  const { ms, paused, toggle } = useSegmentClock(segment.from, end, speed, finish, detail)
  const events = detail.events.filter((e) => e.clock.matchTimeMs <= ms)
  const goals = (id: string) => events.filter((e) => 'Goal' in e.fact && e.fact.Goal.teamId === id).length
  return (
    <div className="grid items-start gap-4 xl:grid-cols-[3fr_1fr]">
      <section className="panel space-y-4 p-4">
        <header className="flex flex-wrap items-center justify-center gap-3 font-bold tabular-nums">
          <span className="text-accent">{teamName(teams, game.home)}</span>
          {goals(game.home)} : {goals(game.away)}
          <span className="text-rose-action">{teamName(teams, game.away)}</span>
          <time className="rounded bg-inset px-3 py-1">{clockText(ms)}</time>
        </header>
        <LivePitch frames={frames} from={segment.from} ms={ms} detail={detail} home={game.home} />
        <div className="flex flex-wrap items-center gap-2">
          <button className="primary" onClick={toggle}>
            {paused ? '继续播放' : '暂停画面'}
          </button>
          {[1, 2, 4, 8].map((n) => (
            <button
              key={n}
              aria-pressed={speed === n}
              className="secondary aria-pressed:text-accent"
              onClick={() => setSpeed(n)}
            >
              {n}×
            </button>
          ))}
          <button className="secondary" onClick={stop}>
            跳到 {clockText(end)} · {live(game) ? '临场调整' : '查看赛果'}
          </button>
        </div>
        <p className="text-xs text-muted">
          1× 对应全场约 30 分钟画面。已结算至 {clockText(end)}，死球和中场自动暂停。
        </p>
      </section>
      <Timeline detail={{ ...detail, events: events.reverse() }} teams={teams} />
    </div>
  )
}
