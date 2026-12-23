import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import { positionLabels } from '@/ui/career/players'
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
  roster: Athlete[]

  lineup?: Lineup
  change: (lineup: Lineup) => void
}) {
  const positions = new Map(lineup?.starters.map((entry) => [entry.athleteId, entry.slotId]))
  const bench = new Set(lineup?.substitutes)
  return (
    <section className="panel">
      <PanelHeader title="一线队名单" description={roster.length + ' 名球员'} />
      <div className="overflow-x-auto px-5 pb-5">
        {roster.length ? (
          <table className="w-full text-sm">
            <thead className="text-left text-muted">
              <tr>
                <th className="pb-3">球员</th>
                <th>位置</th>
                <th>体能</th>
                <th className="text-center">替补</th>
              </tr>
            </thead>
            <tbody>
              {roster.map((player) => (
                <tr key={player.id} className="border-t border-line">
                  <td className="py-3 pr-3 font-semibold whitespace-nowrap">
                    {player.profile.name}
                    {positions.has(player.id) && (
                      <span className="ml-2 rounded bg-accent-soft px-1.5 py-1 text-[11px] text-accent">
                        {positions.get(player.id)}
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
                          positions.has(player.id) ||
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
