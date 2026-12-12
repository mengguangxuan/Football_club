export interface MatchPlayerAnalysis {
  athleteId: string
  teamId: string
  playedSeconds: number
  recordedGoals: number
  recordedShots: number | null
  recoveries: number | null
  heatmap: number[][]
}
