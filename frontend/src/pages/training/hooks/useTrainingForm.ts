import { ScheduleTrainingApi } from '@/apis/training/ScheduleTrainingApi'
import type { TrainingContent } from '@/objects/training/training/TrainingContent'
import { useState } from 'react'
import { type TrainingPlanProps, type Exercise } from '@/pages/training/objects/TrainingPlanProps'
import { localInput } from '@/pages/training/functions/trainingTime'

export function useTrainingForm({ at, team, roster, tactic, run }: TrainingPlanProps) {
  const [exercise, setExercise] = useState<Exercise>('Recovery')
  const [startsAt, setStartsAt] = useState('')
  const [endsAt, setEndsAt] = useState('')
  const [participants, setParticipants] = useState<string[]>([])
  const [slots, setSlots] = useState<string[]>([])
  const from = startsAt || localInput(at.instant, 3)
  const to = endsAt || localInput(at.instant, 4)
  const tactical = exercise === 'BuildUp' || exercise === 'Overlap' || exercise === 'CoverTransition'
  const validParticipants = participants.filter((id) => roster.some((player) => player.id === id))
  const validSlots = slots.filter((id) => tactic?.formation.slots.some((slot) => slot.id === id))
  const valid =
    from &&
    to &&
    from >= localInput(at.instant) &&
    from < to &&
    validParticipants.length > 0 &&
    (!tactical || (!!tactic && validSlots.length > 0))
  async function scheduleTraining() {
    if (!valid) return
    let content: TrainingContent
    if (tactical) {
      if (!tactic) return
      content = { Tactical: { exercise, tacticId: tactic.id, version: tactic.version, slots: validSlots } }
    } else content = { Foundation: { exercise } }
    const accepted = await run(
      (send) =>
        send(
          (write) =>
            new ScheduleTrainingApi({
              write,
              trainingId: crypto.randomUUID(),
              teamId: team,
              startsAt: new Date(from + '+08:00').toISOString(),
              endsAt: new Date(to + '+08:00').toISOString(),
              content,
              participants: validParticipants,
            }),
        ),
      '训练已排入日程。',
    )
    if (accepted) {
      setParticipants([])
      setSlots([])
    }
  }
  return {
    exercise,
    setExercise,
    from,
    to,
    setStartsAt,
    setEndsAt,
    participants,
    setParticipants,
    validParticipants,
    slots,
    setSlots,
    tactical,
    valid,
    scheduleTraining,
  }
}
