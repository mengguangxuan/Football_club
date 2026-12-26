import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import { positionLabels, type SquadPlayer } from '@/ui/career/players'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { Empty } from '@/ui/career/Empty'
import { Abilities } from '@/pages/squad/components/Abilities'

export function Roster({
  available,
  roster,
  lineup,
  change,
}: {
  available: string[]
  roster: SquadPlayer[]

  lineup?: Lineup
  change: (lineup: Lineup) => void
}) {
  const starters = new Set(lineup?.starters.map((entry) => entry.athleteId))
  const bench = new Set(lineup?.substitutes)
  return (
    <section className="panel">
      <PanelHeader title="一线队名单" description={roster.length + ' 名球员' +
        (roster.some((p) => p.shirt?.assigned) ? ' · * 为游戏分配的号码' : '')} />
      <div className="overflow-x-auto px-5 pb-5">
        {roster.length ? (
          <table className="w-full text-sm">
            <thead className="text-left text-muted">
              <tr className="[&>th]:pb-3">
                <th className="pr-3 whitespace-nowrap">号码</th>
                <th>球员</th>
                <th>位置</th>
                <th>体能</th>
                <th className="text-center">替补</th>
              </tr>
            </thead>
            <tbody>
              {roster.map((player) => (
                <tr key={player.id} className="border-t border-line">
                  <td className="pr-3">
                    <span className="inline-flex h-7 min-w-7 items-center justify-center rounded-md bg-inset px-1 text-sm font-bold tabular-nums"
                      title={player.shirt?.assigned ? '游戏分配' : undefined}>
                      {player.shirt?.number ?? '—'}{player.shirt?.assigned && <sup className="ml-0.5 text-muted">*</sup>}
                    </span>
                  </td>
                  <td className="py-3 pr-3 font-semibold whitespace-nowrap">
                    {player.profile.name}
                    {starters.has(player.id) && (
                      <span className="ml-2 rounded bg-accent-soft px-1.5 py-1 text-[11px] text-accent">
                        首发
                      </span>
                    )}
                    <Abilities player={player} />
                  </td>
                  <td className="pr-3 text-muted whitespace-nowrap">
                    {player.profile.positions.map((value) => positionLabels[value.position]).join(' / ')}
                  </td>
                  <td
                    className={`pr-3 font-mono ${player.condition.fitness >= 85 ? 'text-accent' : 'text-muted'}`}
                  >
                    {player.condition.fitness}
                  </td>
                  <td className="text-center">
                    {lineup && (
                      <input
                        type="checkbox"
                        checked={bench.has(player.id)}
                        aria-label={player.profile.name + '列入替补'}
                        className="size-4 accent-accent"
                        disabled={
                          starters.has(player.id) ||
                          !available.includes(player.id) ||
                          (!bench.has(player.id) && lineup.substitutes.length >= 12)
                        }
                        onChange={(event) =>
                          change({
                            ...lineup,
                            substitutes: event.target.checked
                              ? [...lineup.substitutes, player.id]
                              : lineup.substitutes.filter((id) => id !== player.id),
                          })
                        }
                      />
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : (
          <Empty>当前没有登记在队的球员。</Empty>
        )}
      </div>
    </section>
  )
}
