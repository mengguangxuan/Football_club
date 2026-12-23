import { TrainingPlan } from './components/TrainingPlan'
import { GetTrainingSessionsApi } from '@/apis/training/GetTrainingSessionsApi'
import { useCareer, read } from '@/layouts/career'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { selectionAt, fixturesAt } from '@/layouts/queries'
export function Training() {
  const { at, team, busy, run } = useCareer()
  const query = useQuery(JSON.stringify([at, team]), async () => {
    const [selection, fixtures, sessions] = await Promise.all([
      selectionAt(at, team),
      fixturesAt(at, team),
      new GetTrainingSessionsApi({ ...read(at), teamId: team }).send(),
    ])
    return { roster: selection.roster, tactic: selection.tactic, games: fixtures.games, sessions }
  })
  return (
    <QueryView query={query}>
      {(data) => <TrainingPlan {...data} at={at} team={team} busy={busy} run={run} />}
    </QueryView>
  )
}
