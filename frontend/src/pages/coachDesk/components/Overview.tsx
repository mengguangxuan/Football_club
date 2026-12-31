import { playerName } from '@/ui/career/players'
import { inbox } from '@/pages/dressingRoom/functions/requests'
import type { BoardAmbition } from '@/objects/squad/team/BoardAmbition'
import { formationMarkers } from '@/ui/pitch/formationMarkers'
import { Pitch } from '@/ui/pitch/Pitch'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { Empty } from '@/ui/career/Empty'
import { type OverviewProps } from '@/pages/coachDesk/objects/OverviewProps'
import { NextMatch } from '@/pages/coachDesk/components/NextMatch'
import { ClubMetrics } from '@/pages/coachDesk/components/ClubMetrics'
import { LeagueTable } from '@/pages/coachDesk/components/LeagueTable'
import { Upcoming } from '@/pages/coachDesk/components/Upcoming'

const boardGoals: Record<BoardAmbition, string> = {
  AvoidRelegation: '保级',
  MidTable: '稳居联赛中游',
  ChallengeForTitle: '争夺联赛冠军',
}
export function Overview(props: OverviewProps) {
  const { team, teams, tactic, lineup, roster, navigate } = props
  const { waiting, promised } = inbox(props.requests)
  const latest = waiting[0] ?? promised[0]
  const board = teams.find((item) => item.id === team)?.board
  return (
    <div className="space-y-5">
      <NextMatch {...props} />
      {latest && (
        <button type="button" className="panel flex w-full flex-wrap items-center justify-between gap-3 p-4 text-left"
          onClick={() => navigate('room')}>
          <span className="space-y-1">
            <strong className="block text-sm text-accent">球员来信 · {waiting.length} 待回复 · {promised.length} 待兑现</strong>
            <span className="block text-sm">{playerName(roster, latest.athleteId)} · {latest.reply ?? latest.statement}</span>
          </span>
          <span className="text-sm text-accent">进更衣室 →</span>
        </button>
      )}
      <ClubMetrics {...props} />
      {board && (
        <section className="panel flex flex-wrap items-center justify-between gap-2 px-5 py-3.5 text-sm">
          <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
            <h2 className="text-muted">董事会目标</h2>
            <span className="font-bold text-accent">{boardGoals[board.ambition]}</span>
          </div>
          <p className="text-muted">主席 · {board.chairperson}</p>
        </section>
      )}
      <div className="grid gap-5 xl:grid-cols-[1.55fr_1fr]">
        <section className="panel">
          <PanelHeader
            title="赛前战术板"
            description={tactic ? '基准站位 · 当前首发草案' : undefined}
            action={
              <button className="secondary" onClick={() => navigate('tactics')}>
                编辑战术
              </button>
            }
          />
          <div className="px-5 pb-5">
            {tactic && lineup ? (
              <Pitch markers={formationMarkers(tactic, lineup, roster)} />
            ) : (
              <Empty>保存战术后即可查看站位。</Empty>
            )}
          </div>
        </section>
        <LeagueTable {...props} />
      </div>
      <Upcoming {...props} />
    </div>
  )
}
