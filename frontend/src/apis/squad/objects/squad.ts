export type Position =
  'Goalkeeper' | 'CentreBack' | 'FullBack' | 'DefensiveMidfield' |
  'CentralMidfield' | 'AttackingMidfield' | 'Winger' | 'Striker'

export interface Athlete {
  id: string
  profile: {
    name: string
    birthDate: string | null
    preferredFoot: 'Left' | 'Right' | 'Both' | null
    positions: { position: Position; proficiency: number }[]
    traits: string[]
  }
  attributes: {
    physical_balance: number
    physical_reaction: number
    physical_acceleration: number
    physical_velocity: number
    physical_stamina: number
    physical_agility: number
    physical_shotpower: number
    technical_standingtackle: number
    technical_slidingtackle: number
    technical_ballcontrol: number
    technical_dribble: number
    technical_shortpass: number
    technical_highpass: number
    technical_header: number
    technical_shot: number
    technical_volley: number
    mental_calmness: number
    mental_workrate: number
    mental_resilience: number
    mental_defensivepositioning: number
    mental_offensivepositioning: number
    mental_vision: number
  }
  condition: { fitness: number; unavailableUntil: string | null }
}

export type BoardAmbition = 'AvoidRelegation' | 'MidTable' | 'ChallengeForTitle'
export interface TeamBoard { chairperson: string; ambition: BoardAmbition }
export interface Team { id: string; name: string; board?: TeamBoard }
export interface Coach { id: string; name: string }
export interface Membership { athleteId: string; teamId: string; startsAt: string; endsAt: string | null }
export interface Appointment {
  coachId: string; teamId: string; startsAt: string; endsAt: string | null
  control: 'Player' | 'Computer'
}
