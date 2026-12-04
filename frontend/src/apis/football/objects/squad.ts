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
    passing: number; pace: number; tackling: number; finishing: number
    positioning: number; goalkeeping: number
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

export interface Conversation {
  coach: Appointment; athleteId: string; at: string; playerStatement: string; coachReply: string
  initiatedBy?: 'Coach' | 'Player' | null
}
