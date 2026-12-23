import { Editor } from './components/Editor'
import { useCareer } from '@/layouts/career'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { selectionAt, fixturesAt } from '@/layouts/queries'
export function Tactics() {
  const { at, team, busy, run, draft } = useCareer()
  const query = useQuery(JSON.stringify([at, team]), async () => {
    const [selection, { fixture }] = await Promise.all([selectionAt(at, team), fixturesAt(at, team)])
    return { ...selection, fixture }
  })
  return (
    <QueryView query={query}>
      {({ roster, squad, tactic, fixture }) => (
        <Editor
          roster={roster}
          tactic={tactic}
          {...draft(team, fixture, roster, squad.available, tactic)}
          teamId={team}
          key={tactic.id + tactic.version}
          fixture={fixture}
          busy={busy}
          run={run}
        />
      )}
    </QueryView>
  )
}
