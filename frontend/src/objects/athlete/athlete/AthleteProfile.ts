import type { AthleteTrait } from '@/objects/athlete/athlete/AthleteTrait'
import type { Foot } from '@/objects/athlete/athlete/Foot'
import type { PositionProficiency } from '@/objects/athlete/athlete/PositionProficiency'

export interface AthleteProfile {
  name: string
  birthDate: string | null
  preferredFoot: Foot | null
  positions: PositionProficiency[]
  traits: AthleteTrait[]
}
