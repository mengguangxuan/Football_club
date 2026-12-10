import type { FormationSlot, Tactic } from '../../../apis/matches/objects/match'
import type { Position } from '../../../apis/squad/objects/squad'

export const clubTacticId = 'club-match-plan'
export const opponentTacticId = 'opponent-match-plan'

const slotData: [string, Position, number, number, number, number][] = [
  ['GK', 'Goalkeeper', 8, 50, 7, 50],
  ['LB', 'FullBack', 35, 14, 25, 16], ['LCB', 'CentreBack', 25, 36, 25, 38],
  ['RCB', 'CentreBack', 25, 64, 25, 62], ['RB', 'FullBack', 38, 86, 25, 84],
  ['DM', 'DefensiveMidfield', 45, 50, 39, 50],
  ['LCM', 'CentralMidfield', 57, 32, 47, 36], ['RCM', 'CentralMidfield', 57, 68, 47, 64],
  ['LW', 'Winger', 73, 15, 58, 19], ['ST', 'Striker', 85, 50, 65, 50],
  ['RW', 'Winger', 73, 85, 58, 81],
]
const slots: FormationSlot[] = slotData.map(([id, position, ax, ay, dx, dy]) =>
  ({ id, position, inPossession: { x: ax, y: ay }, outOfPossession: { x: dx, y: dy } }))

export const defaultTactic: Tactic = {
  id: clubTacticId,
  version: 1,
  formation: { slots },
  instructions: {
    inPossession: { passing: 'Short', focus: 'Right' },
    outOfPossession: { block: 'Mid', pressing: 'WideReception' },
    transition: { onRegain: 'Counter', onLoss: 'Regroup' },
  },
  positions: [
    { slotId: 'RB', inPossession: 'Overlap', outOfPossession: 'Cover' },
    { slotId: 'DM', inPossession: 'OfferSupport', outOfPossession: 'Cover' },
    { slotId: 'ST', inPossession: 'RunBehind', outOfPossession: 'Press' },
  ],
}

export const controlTactic: Tactic = {
  ...defaultTactic, id: opponentTacticId,
  instructions: { ...defaultTactic.instructions, inPossession: { passing: 'Direct', focus: 'Flanks' }, adaptToScore: true },
}
