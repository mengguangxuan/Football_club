import type { FormationSlot, Tactic } from '../../../apis/matches/objects/match'
import type { Position } from '../../../apis/squad/objects/squad'

export const clubTacticId = 'club-match-plan'
export const opponentTacticId = 'opponent-match-plan'

const slotData: [string, Position, number, number][] = [
  ['GK', 'Goalkeeper', 8, 50],
  ['LB', 'FullBack', 35, 14], ['LCB', 'CentreBack', 25, 36],
  ['RCB', 'CentreBack', 25, 64], ['RB', 'FullBack', 38, 86],
  ['DM', 'DefensiveMidfield', 45, 50],
  ['LCM', 'CentralMidfield', 57, 32], ['RCM', 'CentralMidfield', 57, 68],
  ['LW', 'Winger', 73, 15], ['ST', 'Striker', 85, 50],
  ['RW', 'Winger', 73, 85],
]
const slots: FormationSlot[] = slotData.map(([id, position, x, y]) => ({ id, position, point: { x, y } }))

export const defaultTactic: Tactic = {
  id: clubTacticId,
  version: 1,
  formation: { slots },
  instructions: { defenseWidth: 0.70, offenseDepth: 0.34 },
}

export const controlTactic: Tactic = { ...defaultTactic, id: opponentTacticId }
