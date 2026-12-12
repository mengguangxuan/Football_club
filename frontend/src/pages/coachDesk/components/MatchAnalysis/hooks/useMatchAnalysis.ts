import { useEffect, useState } from 'react'
import { GetMatchAnalysisApi } from '../../../../../apis/matches/GetMatchAnalysisApi'
import type { MatchPlayerAnalysis } from '../../../../../apis/matches/objects/matchPlayerAnalysis'

type Load =
  | { status: 'loading' }
  | { status: 'empty' }
  | { status: 'error'; message: string }
  | { status: 'ready'; players: MatchPlayerAnalysis[] }

export function useMatchAnalysis(worldId: string, matchId: string, teamId: string) {
  const [load, setLoad] = useState<Load>({ status: 'loading' })
  const [attempt, setAttempt] = useState(0)
  const [side, setSide] = useState(teamId)
  const [athleteId, selectPlayer] = useState<string>()

  useEffect(() => {
    let current = true
    void new GetMatchAnalysisApi({ worldId, matchId }).send().then(
      players => {
        if (current) setLoad(players.length ? { status: 'ready', players } : { status: 'empty' })
      },
      reason => {
        if (current) setLoad({ status: 'error', message: reason instanceof Error ? reason.message : '赛后分析加载失败。' })
      },
    )
    return () => { current = false }
  }, [worldId, matchId, attempt])

  const players = load.status === 'ready' ? load.players.filter(player => player.teamId === side) : []
  const selected = players.find(player => player.athleteId === athleteId) ?? players[0]

  function selectTeam(team: string) {
    setSide(team)
    selectPlayer(undefined)
  }

  function retry() {
    setLoad({ status: 'loading' })
    setAttempt(value => value + 1)
  }

  return { load, players, side, selected, selectTeam, selectPlayer, retry }
}
