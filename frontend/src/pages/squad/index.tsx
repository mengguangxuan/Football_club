import { Selection } from './components/Selection'
import { useCareer } from '@/layouts/career'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { selectionAt, fixturesAt } from '@/layouts/queries'
export function Squad() {
  const { at, team, draft } = useCareer()
  const query = useQuery(JSON.stringify([at, team]), async () => {
    const [selection, { fixture }] = await Promise.all([selectionAt(at, team), fixturesAt(at, team)])
    return { ...selection, fixture }
  })
  return (
    <QueryView query={query}>
      {({ roster, squad, tactic, fixture }) => (
        <Selection
          roster={roster}
          tactic={tactic}
          {...draft(team, fixture, roster, squad.available, tactic)}
          available={squad.available}
        />
      )}
    </QueryView>
  )
}
