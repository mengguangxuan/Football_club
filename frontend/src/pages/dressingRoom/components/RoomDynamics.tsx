import type { Coach } from '@/objects/squad/coach/Coach'
import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { CoachAppointment } from '@/objects/squad/coach/CoachAppointment'
import type { Relationship } from '@/objects/dressingroom/relationship/Relationship'
import type { RelationshipPerson } from '@/objects/dressingroom/relationship/RelationshipPerson'
import { playerName } from '@/ui/career/players'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { relationshipLabel } from '@/pages/dressingRoom/functions/labels'
import { PlayerActions } from '@/pages/dressingRoom/components/PlayerActions'

export function RoomDynamics({
  athletes,
  coaches,
  relationships,
  coach,
  team,
  worldId,
  revision,
  roster,
}: {
  athletes: Athlete[]
  coaches: Coach[]
  relationships: Relationship[]
  coach: CoachAppointment | null
  team: string
  worldId: string
  revision: number
  roster: Set<string>
}) {
  const name = (id: string) => playerName(athletes, id)
  const active = (person: RelationshipPerson) =>
    'Player' in person ? roster.has(person.Player.id) : coach?.coachId === person.Coach.id
  const personName = (person: RelationshipPerson) =>
    'Player' in person
      ? name(person.Player.id)
      : (coaches.find((coach) => coach.id === person.Coach.id)?.name ?? '教练')
  const personKey = (person: RelationshipPerson) =>
    'Player' in person ? 'player:' + person.Player.id : 'coach:' + person.Coach.id
  const relations = relationships.filter(
    (edge) => edge.teamId === team && active(edge.from) && active(edge.to),
  )
  return (
    <section className="panel min-w-0">
      <PanelHeader title="更衣室动态" />
      <div className="grid gap-5 px-5 pb-5 md:grid-cols-2">
        <div>
          <h3 className="mb-2 text-sm font-semibold">当前关系</h3>
          <p className="mb-2 text-xs text-muted">箭头表示左侧人物对右侧人物的评价，范围 −100 到 +100。</p>
          {relations.length === 0 && <p className="text-sm text-muted">暂无已记录的队内关系。</p>}
          <ul className="max-h-56 space-y-2 overflow-y-auto text-sm">
            {relations.map(({ from, to, score }) => {
              const label = relationshipLabel(score)
              return (
                <li
                  className="flex flex-wrap items-center justify-between gap-x-3 rounded-lg bg-inset px-3 py-2"
                  key={JSON.stringify([personKey(from), personKey(to)])}
                >
                  <span>
                    {personName(from)} <span aria-label="对">→</span> {personName(to)}
                  </span>
                  <span className="text-xs text-muted">{label}</span>
                </li>
              )
            })}
          </ul>
        </div>
        <PlayerActions
          worldId={worldId}
          team={team}
          revision={revision}
          name={name}
          personName={personName}
        />
      </div>
    </section>
  )
}
