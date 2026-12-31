import { Meetings } from './components/Meetings'
import { Motivation } from './components/Motivation'
import { PlayerInbox } from './components/PlayerInbox'
import { useRoom, type RoomData } from './hooks/useRoom'
import { ConversationPanel } from './components/ConversationPanel'
import { playerName } from '@/ui/career/players'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { Empty } from '@/ui/career/Empty'
import { useCareer } from '@/layouts/career'
import { QueryView } from '@/system/api/useQuery'
import { RoomDynamics } from './components/RoomDynamics'
import { useState } from 'react'
export function Room() {
  const [selected, select] = useState('')
  const query = useRoom()
  return (
    <QueryView query={query}>
      {(data) => <Conversations {...data} selected={selected} select={select} />}
    </QueryView>
  )
}

function Conversations({
  selected,
  select,
  roster,
  conversations,
  coaches,
  relationships,
  requests,
  meetings,
  coach,
}: RoomData & { selected: string; select: (id: string) => void }) {
  const { at, team, busy, run } = useCareer()
  const { worldId, revision } = at
  const history = conversations.filter((value) => value.coach.teamId === team)
  const contacts = [
    ...new Set([...roster.map((player) => player.id), ...history.map((entry) => entry.athleteId)]),
  ]
  const athleteId = contacts.includes(selected) ? selected : contacts[0]
  if (!athleteId) return <Empty>球队暂时没有可谈话的球员。</Empty>
  const canTalk = roster.some((player) => player.id === athleteId)
  const name = playerName(roster, athleteId)

  return (
    <div className="space-y-5">
      <PlayerInbox requests={requests} roster={roster} />
      {coach?.control === 'Player' && roster.length > 0 && <>
        <Meetings roster={roster} meetings={meetings} requests={requests} />
        <Motivation roster={roster} />
      </>}
      <div className="grid items-start gap-5 lg:grid-cols-[minmax(200px,0.75fr)_minmax(0,2fr)]">
        <section className="panel">
          <PanelHeader title="球员" />
          <div className="max-h-[560px] space-y-1 overflow-y-auto px-3 pb-3">
            {contacts.map((id) => (
              <button
                key={id}
                type="button"
                aria-pressed={id === athleteId}
                onClick={() => select(id)}
                className={`block w-full rounded-lg px-3 py-2.5 text-left text-sm ${id === athleteId ? 'bg-accent-soft font-semibold text-accent' : 'text-slate-200 hover:bg-inset'}`}
              >
                {playerName(roster, id)}
              </button>
            ))}
          </div>
        </section>
        <ConversationPanel
          key={athleteId}
          name={name}
          athleteId={athleteId}
          team={team}
          history={history.filter((entry) => entry.athleteId === athleteId)}
          canTalk={canTalk}
          busy={busy}
          run={run}
        />
      </div>
      <RoomDynamics
        athletes={roster}
        coaches={coaches}
        relationships={relationships}
        coach={coach}
        team={team}
        worldId={worldId}
        revision={revision}
        roster={new Set(roster.map((player) => player.id))}
      />
    </div>
  )
}
