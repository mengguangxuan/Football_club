import { useState } from 'react'
import { RecordConversationApi } from '../../../apis/football/RecordConversationApi'
import type { CareerState } from '../../../apis/football/objects/career'
import type { Athlete } from '../../../apis/football/objects/squad'
import { dateTime, playerName } from '../functions/football'
import type { Run } from '../objects/desk'
import { Empty, PanelHeader } from './Visuals'

export function Room({ state, team, roster, busy, run }: {
  state: CareerState; team: string; roster: Athlete[]; busy: boolean; run: Run
}) {
  const [athlete, select] = useState('')
  const [playerStatement, setPlayerStatement] = useState('')
  const [coachReply, setCoachReply] = useState('')
  const athleteId = roster.some(player => player.id === athlete) ? athlete : ''
  const history = state.conversations.filter(value => value.coach.teamId === team).slice().reverse()
  async function record() {
    if (!athleteId || !playerStatement.trim() || !coachReply.trim()) return
    const accepted = await run(send => send(write => new RecordConversationApi({
      write, teamId: team, athleteId, playerStatement, coachReply,
    })), '谈话原文已保存。')
    if (accepted) { setPlayerStatement(''); setCoachReply('') }
  }
  return <div className="grid items-start gap-5 xl:grid-cols-2">
    <section className="panel"><PanelHeader title="记录谈话" />
      <form className="space-y-3 px-5 pb-5" onSubmit={event => { event.preventDefault(); void record() }}>
        <label className="space-y-1 text-sm text-muted">球员
          <select className="field" value={athleteId} onChange={event => select(event.target.value)}><option value="">选择球员</option>
            {roster.map(player => <option value={player.id} key={player.id}>{player.profile.name}</option>)}
          </select></label>
        <label className="space-y-1 text-sm text-muted">球员原话<textarea rows={3} maxLength={4000} className="field resize-y"
          value={playerStatement} onChange={event => setPlayerStatement(event.target.value)} /></label>
        <label className="space-y-1 text-sm text-muted">教练答复<textarea rows={3} maxLength={4000} className="field resize-y"
          value={coachReply} onChange={event => setCoachReply(event.target.value)} /></label>
        <button className="primary" disabled={busy || !athleteId || !playerStatement.trim() || !coachReply.trim()}>保存谈话</button>
      </form>
    </section>
    <section className="panel"><PanelHeader title="谈话记录" />
      <div className="space-y-3 px-5 pb-5">{history.length ? history.map((entry, index) =>
        <article className="space-y-2 rounded-xl border border-line bg-inset p-4" key={index}>
          <div className="flex flex-wrap justify-between gap-2"><h3 className="font-semibold">{playerName(state.athletes, entry.athleteId)}</h3><span className="text-sm text-muted">{dateTime(entry.at)}</span></div>
          <p className="text-sm whitespace-pre-wrap text-slate-200">{entry.playerStatement}</p>
          <p className="border-l border-accent pl-3 text-sm whitespace-pre-wrap text-accent">{entry.coachReply}</p>
        </article>) : <Empty>还没有保存的谈话。</Empty>}</div>
    </section>
  </div>
}
