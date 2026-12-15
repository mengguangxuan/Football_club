export interface MatchPlayerAnalysis {
  athleteId: string
  teamId: string
  playedSeconds: number
  recordedGoals: number
  recordedShots: number | null
  keyPasses: number | null
  assists: number | null
  recoveries: number | null
  heatmap: number[][]
}
