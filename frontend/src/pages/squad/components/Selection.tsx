import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { Tactic } from '@/objects/matches/tactics/Tactic'
import { positionLabels } from '@/ui/career/players'
import { formationMarkers } from '@/ui/pitch/formationMarkers'
import { Pitch } from '@/ui/pitch/Pitch'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { Empty } from '@/ui/career/Empty'
import { Roster } from '@/pages/squad/components/Roster'
import { assignSlot } from '@/pages/squad/functions/assignSlot'

export function Selection({
  available,
  roster,
  tactic,
  lineup,
  change,
}: {
  available: string[]
  roster: Athlete[]
  tactic?: Tactic
  lineup?: Lineup
  change: (lineup: Lineup) => void
}) {
  function setSlot(slotId: string, athleteId: string) {
    if (lineup && tactic) change(assignSlot(lineup, tactic, slotId, athleteId))
  }
  return (
    <div className="grid grid-cols-1 items-start gap-5 xl:grid-cols-[minmax(0,1.2fr)_minmax(0,1fr)]">
      <section className="panel">
        <PanelHeader
          title="首发与替补"
          description={
            lineup
              ? '已选 ' + lineup.starters.length + ' 名首发 · ' + lineup.substitutes.length + ' 名替补'
              : undefined
          }
        />
        <div className="px-5 pb-5">
          {tactic && lineup ? (
            <>
              <Pitch markers={formationMarkers(tactic, lineup, roster)} />
              <div className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-3">
                {tactic.formation.slots.map((slot) => (
                  <label key={slot.id} className="space-y-1">
                    <span className="block text-xs text-muted">
                      {slot.id} · {positionLabels[slot.position]}
                    </span>
                    <select
                      className="field"
                      value={lineup.starters.find((entry) => entry.slotId === slot.id)?.athleteId ?? ''}
                      onChange={(event) => setSlot(slot.id, event.target.value)}
                    >
                      <option value="">未分配</option>
                      {roster.map((player) => (
                        <option key={player.id} value={player.id} disabled={!available.includes(player.id)}>
                          {player.profile.name}
                        </option>
                      ))}
                    </select>
                  </label>
                ))}
              </div>
            </>
          ) : (
            <Empty>创建战术后可以编辑首发。</Empty>
          )}
        </div>
      </section>
      <Roster available={available} roster={roster} lineup={lineup} change={change} />
    </div>
  )
}
