import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { CoachId } from '@/objects/squad/coach/CoachId'

export type RelationshipPerson = { Player: { id: AthleteId } } | { Coach: { id: CoachId } }
