import type { MatchReport } from '../../../../apis/matches/objects/matchPlayerAnalysis'
import type { Score } from '../../../../apis/matches/objects/match'

export type AnalysisView = '赛后速览' | '球队分析' | '球员分析'

export function AnalysisNavigation({ view, setView, report, matchId, score }: {
  view: AnalysisView; setView: (view: AnalysisView) => void; report: MatchReport; matchId: string; score?: Score
}) {
  return <nav aria-label="分析视图" className="flex flex-wrap gap-2 border-b border-line pb-3">
    {(['赛后速览', '球队分析', '球员分析'] as const).map(name => <button type="button" key={name}
      className={view === name ? 'primary' : 'secondary'} aria-pressed={view === name}
      onClick={() => setView(name)}>{name}</button>)}
    <button className="secondary ml-auto" type="button" onClick={() => {
      const { players, teams, possession } = report
      const url = URL.createObjectURL(new Blob([JSON.stringify({ matchId, score, players, teams, possession }, null, 2)], { type: 'application/json' }))
      const link = document.createElement('a')
      link.href = url
      link.download = 'match-' + matchId + '.json'
      link.click()
      setTimeout(() => URL.revokeObjectURL(url), 1000)
    }}>导出 JSON</button>
  </nav>
}
