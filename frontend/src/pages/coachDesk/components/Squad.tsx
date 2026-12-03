import type { CareerState } from '../../../apis/football/objects/career'
import type { Lineup, Tactic } from '../../../apis/football/objects/match'
import type { Athlete } from '../../../apis/football/objects/squad'
import { formationMarkers, isAvailable, positionLabels } from '../functions/football'
import { Empty, PanelHeader, Pitch } from './Visuals'

export function Squad({ state, roster, tactic, lineup, change }: {
  state: CareerState; roster: Athlete[]; tactic?: Tactic; lineup?: Lineup; change: (lineup: Lineup) => void
}) {
  const positions = new Map(lineup?.starters.map(entry => [entry.athleteId, entry.slotId]))
  const bench = new Set(lineup?.substitutes)

  function setSlot(slotId: string, athleteId: string) {
    if (!lineup || !tactic) return
    const occupying = lineup.starters.find(entry => entry.slotId === slotId)?.athleteId
    if (occupying === athleteId) return
    const oldSlot = positions.get(athleteId)
    const starters = lineup.starters.filter(entry => entry.slotId !== slotId && entry.athleteId !== athleteId)
    if (athleteId) starters.push({ slotId, athleteId })
    if (oldSlot && occupying) starters.push({ slotId: oldSlot, athleteId: occupying })
    starters.sort((a, b) => tactic.formation.slots.findIndex(slot => slot.id === a.slotId) - tactic.formation.slots.findIndex(slot => slot.id === b.slotId))
    const substitutes = lineup.substitutes.filter(id => id !== athleteId)
    if (occupying && !oldSlot && !substitutes.includes(occupying) && substitutes.length < 12) substitutes.push(occupying)
    change({ starters, substitutes })
  }

  return <div className="grid items-start gap-5 xl:grid-cols-[1.2fr_1fr]">
    <section className="panel">
      <PanelHeader title="首发与替补" description={lineup ? '已选 ' + lineup.starters.length + ' 名首发 · ' + lineup.substitutes.length + ' 名替补' : undefined} />
      <div className="px-5 pb-5">
        {tactic && lineup ? <>
          <Pitch markers={formationMarkers(tactic, lineup, roster, 'inPossession')} />
          <div className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-3">
            {tactic.formation.slots.map(slot => <label key={slot.id} className="space-y-1">
              <span className="block text-xs text-muted">{slot.id} · {positionLabels[slot.position]}</span>
              <select className="field" value={lineup.starters.find(entry => entry.slotId === slot.id)?.athleteId ?? ''}
                onChange={event => setSlot(slot.id, event.target.value)}>
                <option value="">未分配</option>
                {roster.map(player => <option key={player.id} value={player.id} disabled={!isAvailable(player, state.at)}>{player.profile.name}</option>)}
              </select>
            </label>)}
          </div>
        </> : <Empty>创建战术后可以编辑首发。</Empty>}
      </div>
    </section>
    <section className="panel">
      <PanelHeader title="一线队名单" description={roster.length + ' 名球员'} />
      <div className="overflow-x-auto px-5 pb-5">
        {roster.length ? <table className="w-full text-sm">
          <thead className="text-left text-muted"><tr><th className="pb-3">球员</th><th>位置</th><th>体能</th><th className="text-center">替补</th></tr></thead>
          <tbody>{roster.map(player => <tr key={player.id} className="border-t border-line">
            <td className="py-3 pr-3 font-semibold whitespace-nowrap">{player.profile.name}
              {positions.has(player.id) && <span className="ml-2 rounded bg-accent-soft px-1.5 py-1 text-[11px] text-accent">{positions.get(player.id)}</span>}
            </td>
            <td className="pr-3 text-muted whitespace-nowrap">{player.profile.positions.map(value => positionLabels[value.position]).join(' / ')}</td>
            <td className={`pr-3 font-mono ${player.condition.fitness >= 85 ? 'text-accent' : 'text-muted'}`}>{player.condition.fitness}</td>
            <td className="text-center">{lineup && <input type="checkbox" checked={bench.has(player.id)}
              aria-label={player.profile.name + '列入替补'}
              className="size-4 accent-accent"
              disabled={positions.has(player.id) || !isAvailable(player, state.at) || (!bench.has(player.id) && lineup.substitutes.length >= 12)}
              onChange={event => change({ ...lineup, substitutes: event.target.checked
                ? [...lineup.substitutes, player.id] : lineup.substitutes.filter(id => id !== player.id) })} />}</td>
          </tr>)}</tbody>
        </table> : <Empty>当前没有登记在队的球员。</Empty>}
      </div>
    </section>
  </div>
}
