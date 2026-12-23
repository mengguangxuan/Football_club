import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Tactic } from '@/objects/matches/tactics/Tactic'
import { useTrainingForm } from '@/pages/training/hooks/useTrainingForm'

export function Participants({
  roster,
  tactic,
  form,
}: {
  roster: Athlete[]
  tactic?: Tactic
  form: ReturnType<typeof useTrainingForm>
}) {
  const { participants, setParticipants, validParticipants, tactical, slots, setSlots } = form
  return (
    <>
      {' '}
      <fieldset className="space-y-2">
        <legend className="mb-2 text-sm text-muted">参与球员</legend>
        <button
          className="secondary"
          type="button"
          onClick={() =>
            setParticipants(
              validParticipants.length === roster.length ? [] : roster.map((player) => player.id),
            )
          }
        >
          {validParticipants.length === roster.length && roster.length > 0 ? '清除选择' : '全选球员'}
        </button>
        <div className="grid grid-cols-2 gap-1.5 sm:grid-cols-3">
          {roster.map((player) => (
            <label
              className="flex cursor-pointer items-center gap-2 rounded-lg border border-line bg-inset px-2.5 py-2 text-sm"
              key={player.id}
            >
              <input
                className="accent-accent"
                type="checkbox"
                checked={participants.includes(player.id)}
                onChange={(event) =>
                  setParticipants((previous) =>
                    event.target.checked
                      ? [...previous, player.id]
                      : previous.filter((id) => id !== player.id),
                  )
                }
              />
              {player.profile.name}
            </label>
          ))}
        </div>
      </fieldset>
      {tactical && tactic && (
        <fieldset className="space-y-2">
          <legend className="mb-2 text-sm text-muted">演练槽位 · V{tactic.version}</legend>
          <div className="flex flex-wrap gap-2">
            {tactic.formation.slots.map((slot) => (
              <label
                className="flex items-center gap-2 rounded-lg bg-inset px-2.5 py-2 text-sm"
                key={slot.id}
              >
                <input
                  type="checkbox"
                  className="accent-accent"
                  checked={slots.includes(slot.id)}
                  onChange={(event) =>
                    setSlots((previous) =>
                      event.target.checked ? [...previous, slot.id] : previous.filter((id) => id !== slot.id),
                    )
                  }
                />
                {slot.id}
              </label>
            ))}
          </div>
        </fieldset>
      )}
    </>
  )
}
