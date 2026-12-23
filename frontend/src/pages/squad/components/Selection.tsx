import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { Tactic } from '@/objects/matches/tactics/Tactic'
import { positionLabels } from '@/ui/career/players'
import { formationMarkers } from '@/ui/pitch/formationMarkers'
import { Pitch } from '@/ui/pitch/Pitch'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { Empty } from '@/ui/career/Empty'
const abilityLabels: Record<keyof Athlete['attributes'], string> = {
  physical_balance: '平衡',
  physical_reaction: '反应',
  physical_acceleration: '加速',
  physical_velocity: '速度',
  physical_stamina: '耐力',
  physical_agility: '敏捷',
  physical_shotpower: '射门力量',
  technical_standingtackle: '抢断',
  technical_slidingtackle: '铲球',
  technical_ballcontrol: '控球',
  technical_dribble: '盘带',
  technical_shortpass: '短传',
  technical_highpass: '高球',
  technical_header: '头球*',
  technical_shot: '射门',
  technical_volley: '凌空抽射',
  mental_calmness: '冷静',
  mental_workrate: '投入',
  mental_resilience: '韧性*',
  mental_defensivepositioning: '防守站位',
  mental_offensivepositioning: '进攻站位*',
  mental_vision: '视野',
}

function Abilities({ player }: { player: Athlete }) {
  return (
    <details className="mt-1 whitespace-normal text-xs font-normal">
      <summary className="cursor-pointer text-accent">基础能力</summary>
      {(['身体', '技术', '精神'] as const).map((name, i) => (
        <div key={name} className="mt-2">
          <strong>{name}</strong>
          <dl className="mt-1 min-w-32 space-y-1">
            {(Object.keys(abilityLabels) as (keyof Athlete['attributes'])[])
              .filter((key) => key.startsWith(['physical_', 'technical_', 'mental_'][i]))
              .map((key) => (
                <div key={key} className="flex justify-between gap-3">
                  <dt className="text-muted">{abilityLabels[key]}</dt>
                  <dd className="font-mono">{Math.round(100 * player.attributes[key])}</dd>
                </div>
              ))}
          </dl>
        </div>
      ))}
      <p className="mt-2 text-muted">* 当前引擎尚未使用</p>
    </details>
  )
}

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
  const positions = new Map(lineup?.starters.map((entry) => [entry.athleteId, entry.slotId]))
  const bench = new Set(lineup?.substitutes)

  function setSlot(slotId: string, athleteId: string) {
    if (!lineup || !tactic) return
    const occupying = lineup.starters.find((entry) => entry.slotId === slotId)?.athleteId
    if (occupying === athleteId) return
    const oldSlot = positions.get(athleteId)
    const starters = lineup.starters.filter(
      (entry) => entry.slotId !== slotId && entry.athleteId !== athleteId,
    )
    if (athleteId) starters.push({ slotId, athleteId })
    if (oldSlot && occupying) starters.push({ slotId: oldSlot, athleteId: occupying })
    starters.sort(
      (a, b) =>
        tactic.formation.slots.findIndex((slot) => slot.id === a.slotId) -
        tactic.formation.slots.findIndex((slot) => slot.id === b.slotId),
    )
    const substitutes = lineup.substitutes.filter((id) => id !== athleteId)
    if (occupying && !oldSlot && !substitutes.includes(occupying) && substitutes.length < 12)
      substitutes.push(occupying)
    change({ starters, substitutes })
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
    </div>
  )
}
