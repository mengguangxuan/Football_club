import { Selection } from './components/Selection'
import { useCareer } from '@/layouts/career'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { selectionAt, fixturesAt } from '@/layouts/queries'
import { SquadDepthPanel } from '@/ui/career/SquadDepthPanel'
import { LineupAdvice } from './components/LineupAdvice'
import { RotationPanel } from './components/RotationPanel'
export function Squad() {
  const { at, team, draft } = useCareer()
  const query = useQuery(JSON.stringify([at, team]), async () => {
    const [selection, { fixture }] = await Promise.all([selectionAt(at, team), fixturesAt(at, team)])
    return { ...selection, fixture }
  })
  return (
    <QueryView query={query}>
      {({ roster, squad, tactic, fixture }) => {
        const current = draft(team, fixture, roster, squad.available, tactic)
        return (
          <>
            <SquadDepthPanel roster={roster} tactic={tactic} />
            <RotationPanel key={team + ':' + at.revision} roster={roster} />
            {fixture && 'Scheduled' in fixture.state &&
              <LineupAdvice key={fixture.id} matchId={fixture.id} roster={roster} tactic={tactic} {...current} />}
            <Selection roster={roster} tactic={tactic} {...current} available={squad.available} />
          </>
        )
      }}
    </QueryView>
  )
}
