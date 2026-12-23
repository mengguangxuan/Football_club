import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'

export type GoalCredit = { ScoredBy: { athleteId: AthleteId } } | { OwnGoalBy: { athleteId: AthleteId } }
