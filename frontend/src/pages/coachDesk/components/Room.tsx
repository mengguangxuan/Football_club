import { useEffect, useRef, useState } from 'react'
import { RecordConversationApi } from '../../../apis/dressingroom/RecordConversationApi'
import { TalkToPlayerApi } from '../../../apis/dressingroom/TalkToPlayerApi'
import type { CareerState } from '../../../apis/career/objects/career'
import type { Athlete } from '../../../apis/squad/objects/squad'
import type { Conversation } from '../../../apis/dressingroom/objects/dressingRoom'
import { dateTime, playerName } from '../functions/football'
import type { Run } from '../objects/desk'
import { RoomDynamics } from './RoomDynamics'
import { Empty, PanelHeader } from './Visuals'

export function Room({ state, team, roster, busy, run, worldId, revision }: {
  state: CareerState; team: string; roster: Athlete[]; busy: boolean; run: Run; worldId: string; revision: number
}) {
  const [selected, select] = useState('')
  const history = state.conversations.filter(value => value.coach.teamId === team)
  const contacts = [...new Set([...roster.map(player => player.id), ...history.map(entry => entry.athleteId)])]
  const athleteId = contacts.includes(selected) ? selected : contacts[0]
  if (!athleteId) return <Empty>球队暂时没有可谈话的球员。</Empty>
  const canTalk = roster.some(player => player.id === athleteId)
  const name = playerName(state.athletes, athleteId)

  return <div className="space-y-5">
    <div className="grid items-start gap-5 lg:grid-cols-[minmax(200px,0.75fr)_minmax(0,2fr)]">
    <section className="panel">
      <PanelHeader title="球员" />
      <div className="max-h-[560px] space-y-1 overflow-y-auto px-3 pb-3">
        {contacts.map(id => <button key={id} type="button" aria-pressed={id === athleteId}
          onClick={() => select(id)}
          className={`block w-full rounded-lg px-3 py-2.5 text-left text-sm ${id === athleteId ? 'bg-accent-soft font-semibold text-accent' : 'text-slate-200 hover:bg-inset'}`}>
          {playerName(state.athletes, id)}
        </button>)}
      </div>
    </section>
    <ConversationPanel key={athleteId} name={name} athleteId={athleteId} team={team}
      history={history.filter(entry => entry.athleteId === athleteId)} canTalk={canTalk} busy={busy} run={run} />
    </div>
    <RoomDynamics state={state} team={team} worldId={worldId} revision={revision} roster={new Set(roster.map(player => player.id))} />
  </div>
}

function ConversationPanel({ name, athleteId, team, history, canTalk, busy, run }: {
  name: string; athleteId: string; team: string; history: Conversation[]; canTalk: boolean; busy: boolean; run: Run
}) {
  const [message, setMessage] = useState('')
  const [statement, setStatement] = useState('')
  const [reply, setReply] = useState('')
  const log = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (log.current) log.current.scrollTop = log.current.scrollHeight
  }, [history.length])

  async function sendMessage() {
    if (!canTalk || !message.trim()) return
    const accepted = await run(send => send(write => new TalkToPlayerApi({ write, teamId: team, athleteId, message })), '球员已回复。')
    if (accepted) setMessage('')
  }

  async function record() {
    if (!canTalk || !statement.trim() || !reply.trim()) return
    const accepted = await run(send => send(write => new RecordConversationApi({
      write, teamId: team, athleteId, playerStatement: statement, coachReply: reply,
    })), '谈话原文已保存。')
    if (accepted) { setStatement(''); setReply('') }
  }

  return <section className="panel min-w-0">
    <PanelHeader title={name} description={canTalk ? '一对一谈话 · 本地模拟回复' : '历史谈话'} />
    <div ref={log} role="log" aria-label={name + '的聊天记录'}
      className="min-h-48 max-h-[445px] space-y-4 overflow-y-auto border-y border-line bg-inset px-4 py-4 sm:px-5">
      {!history.length && <Empty>还没有谈话。可以先聊聊训练、体能或出场安排。</Empty>}
      {history.map((entry, index) => {
        const coach = <Bubble author="教练" text={entry.coachReply} own />
        const player = <Bubble author={name} text={entry.playerStatement} />
        return <div className="space-y-2" key={index}>
          <time dateTime={entry.at} className="block text-center text-xs text-muted">{dateTime(entry.at)}</time>
          {entry.initiatedBy === 'Coach' ? <>{coach}{player}</> : <>{player}{coach}</>}
        </div>
      })}
    </div>
    {canTalk && <div className="space-y-4 p-5">
      <form className="space-y-3" onSubmit={event => { event.preventDefault(); void sendMessage() }}>
        <label className="block text-sm text-muted">给{name}发消息
          <textarea rows={3} maxLength={4000} className="field mt-1 resize-y"
            placeholder="例如：下场你可能首发，最近感觉怎么样？"
            value={message} onChange={event => setMessage(event.target.value)} />
        </label>
        <div className="flex justify-end"><button className="primary" disabled={busy || !message.trim()}>
          {busy ? '正在处理…' : '发送消息'}
        </button></div>
      </form>
      <details className="border-t border-line pt-3">
        <summary className="cursor-pointer text-sm text-muted">补录已有谈话</summary>
        <form className="mt-3 space-y-3" onSubmit={event => { event.preventDefault(); void record() }}>
          <label className="block text-sm text-muted">球员原话<textarea rows={2} maxLength={4000} className="field mt-1 resize-y"
            value={statement} onChange={event => setStatement(event.target.value)} /></label>
          <label className="block text-sm text-muted">教练答复<textarea rows={2} maxLength={4000} className="field mt-1 resize-y"
            value={reply} onChange={event => setReply(event.target.value)} /></label>
          <button className="secondary" disabled={busy || !statement.trim() || !reply.trim()}>保存谈话</button>
        </form>
      </details>
    </div>}
  </section>
}

function Bubble({ author, text, own = false }: { author: string; text: string; own?: boolean }) {
  return <div className={`flex ${own ? 'justify-end' : 'justify-start'}`}>
    <div className={`max-w-[88%] rounded-xl border px-3 py-2.5 sm:max-w-[76%] ${own ? 'border-accent/25 bg-accent-soft text-accent' : 'border-line bg-panel text-slate-100'}`}>
      <p className="mb-1 text-xs font-semibold">{author}</p>
      <p className="text-sm leading-relaxed wrap-anywhere whitespace-pre-wrap">{text}</p>
    </div>
  </div>
}
