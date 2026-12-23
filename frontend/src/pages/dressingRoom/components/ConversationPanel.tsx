import type { CoachConversation } from '@/objects/dressingroom/conversation/CoachConversation'
import { RecordConversationApi } from '@/apis/dressingroom/RecordConversationApi'
import { TalkToPlayerApi } from '@/apis/dressingroom/TalkToPlayerApi'
import { dateTime } from '@/ui/career/date'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { Empty } from '@/ui/career/Empty'
import type { Run } from '@/layouts/useWorldWrite'
import { useEffect, useRef, useState } from 'react'
export function ConversationPanel({
  name,
  athleteId,
  team,
  history,
  canTalk,
  busy,
  run,
}: {
  name: string
  athleteId: string
  team: string
  history: CoachConversation[]
  canTalk: boolean
  busy: boolean
  run: Run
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
    const accepted = await run(
      (send) => send((write) => new TalkToPlayerApi({ write, teamId: team, athleteId, message })),
      '球员已回复。',
    )
    if (accepted) setMessage('')
  }

  async function record() {
    if (!canTalk || !statement.trim() || !reply.trim()) return
    const accepted = await run(
      (send) =>
        send(
          (write) =>
            new RecordConversationApi({
              write,
              teamId: team,
              athleteId,
              playerStatement: statement,
              coachReply: reply,
            }),
        ),
      '谈话原文已保存。',
    )
    if (accepted) {
      setStatement('')
      setReply('')
    }
  }

  return (
    <section className="panel min-w-0">
      <PanelHeader title={name} description={canTalk ? '一对一谈话 · 本地模拟回复' : '历史谈话'} />
      <div
        ref={log}
        role="log"
        aria-label={name + '的聊天记录'}
        className="min-h-48 max-h-[445px] space-y-4 overflow-y-auto border-y border-line bg-inset px-4 py-4 sm:px-5"
      >
        {!history.length && <Empty>还没有谈话。可以先聊聊训练、体能或出场安排。</Empty>}
        {history.map((entry, index) => {
          const coach = <Bubble author="教练" text={entry.coachReply} own />
          const player = <Bubble author={name} text={entry.playerStatement} />
          return (
            <div className="space-y-2" key={index}>
              <time dateTime={entry.at} className="block text-center text-xs text-muted">
                {dateTime(entry.at)}
              </time>
              {entry.initiatedBy === 'Coach' ? (
                <>
                  {coach}
                  {player}
                </>
              ) : (
                <>
                  {player}
                  {coach}
                </>
              )}
            </div>
          )
        })}
      </div>
      {canTalk && (
        <div className="space-y-4 p-5">
          <form
            className="space-y-3"
            onSubmit={(event) => {
              event.preventDefault()
              void sendMessage()
            }}
          >
            <label className="block text-sm text-muted">
              给{name}发消息
              <textarea
                rows={3}
                maxLength={4000}
                className="field mt-1 resize-y"
                placeholder="例如：下场你可能首发，最近感觉怎么样？"
                value={message}
                onChange={(event) => setMessage(event.target.value)}
              />
            </label>
            <div className="flex justify-end">
              <button className="primary" disabled={busy || !message.trim()}>
                {busy ? '正在处理…' : '发送消息'}
              </button>
            </div>
          </form>
          <details className="border-t border-line pt-3">
            <summary className="cursor-pointer text-sm text-muted">补录已有谈话</summary>
            <form
              className="mt-3 space-y-3"
              onSubmit={(event) => {
                event.preventDefault()
                void record()
              }}
            >
              <label className="block text-sm text-muted">
                球员原话
                <textarea
                  rows={2}
                  maxLength={4000}
                  className="field mt-1 resize-y"
                  value={statement}
                  onChange={(event) => setStatement(event.target.value)}
                />
              </label>
              <label className="block text-sm text-muted">
                教练答复
                <textarea
                  rows={2}
                  maxLength={4000}
                  className="field mt-1 resize-y"
                  value={reply}
                  onChange={(event) => setReply(event.target.value)}
                />
              </label>
              <button className="secondary" disabled={busy || !statement.trim() || !reply.trim()}>
                保存谈话
              </button>
            </form>
          </details>
        </div>
      )}
    </section>
  )
}

function Bubble({ author, text, own = false }: { author: string; text: string; own?: boolean }) {
  return (
    <div className={`flex ${own ? 'justify-end' : 'justify-start'}`}>
      <div
        className={`max-w-[88%] rounded-xl border px-3 py-2.5 sm:max-w-[76%] ${own ? 'border-accent/25 bg-accent-soft text-accent' : 'border-line bg-panel text-slate-100'}`}
      >
        <p className="mb-1 text-xs font-semibold">{author}</p>
        <p className="text-sm leading-relaxed wrap-anywhere whitespace-pre-wrap">{text}</p>
      </div>
    </div>
  )
}
