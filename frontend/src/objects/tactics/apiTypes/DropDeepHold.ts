import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'

export type DropDeepHold =
  | { Transition: { player: AthleteId } }
  | { TooDeep: { player: AthleteId } }
  | { NoSpace: { player: AthleteId } }
