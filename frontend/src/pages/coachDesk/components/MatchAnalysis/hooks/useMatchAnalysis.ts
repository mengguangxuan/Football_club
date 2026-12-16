import type { AnalysisView } from '../AnalysisNavigation'
import { useEffect, useState } from 'react'
import { GetMatchReportApi } from '../../../../../apis/matches/GetMatchReportApi'
import type { MatchReport } from '../../../../../apis/matches/objects/matchPlayerAnalysis'

type Load =
  | { status: 'loading' }
  | { status: 'empty' }
  | { status: 'error'; message: string }
  | ({ status: 'ready' } & MatchReport)

export function useMatchAnalysis(worldId: string, matchId: string, teamId: string) {
  const [load, setLoad] = useState<Load>({ status: 'loading' })
  const [view, setView] = useState<AnalysisView>('赛后速览')
  const [attempt, setAttempt] = useState(0)
  const [side, setSide] = useState(teamId)
  const [athleteId, selectPlayer] = useState<string>()

  useEffect(() => {
    let current = true
    void new GetMatchReportApi({ worldId, matchId }).send().then(
      report => {
        if (current) setLoad(report.players.length ? { status: 'ready', ...report } : { status: 'empty' })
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

  return { view, setView, load, players, side, selected, selectTeam, selectPlayer, retry }
}
