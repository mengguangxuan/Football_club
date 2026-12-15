export interface PlayerPassing {
  attempts: number
  completed: number
  opponentControl: number
  outOfPlay: number
  returnedToPasser: number
  unresolved: number
  connections: { receiver: string; count: number }[]
}

export interface MatchPlayerAnalysis {
  athleteId: string
  teamId: string
  playedSeconds: number
  recordedGoals: number
  recordedShots: number | null
  keyPasses: number | null
  assists: number | null
  passing: PlayerPassing | null
  recoveries: number | null
  heatmap: number[][]
}
