import type { CoachConversation } from '@/objects/dressingroom/conversation/CoachConversation'
import { dateTime } from '@/ui/career/date'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { Empty } from '@/ui/career/Empty'
import type { Run } from '@/layouts/useWorldWrite'
import { useEffect, useRef } from 'react'
import { MessageForm } from '@/pages/dressingRoom/components/MessageForm'
import { RecordConversation } from '@/pages/dressingRoom/components/RecordConversation'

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
  const actions = { team, athleteId, busy, run }
  const log = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (log.current) log.current.scrollTop = log.current.scrollHeight
  }, [history.length])

  return (
    <section className="panel min-w-0">
      <PanelHeader title={name} description={canTalk ? '一对一谈话 · 可追问上次的话题' : '历史谈话'} />
      <div
        ref={log}
        role="log"
        aria-label={name + '的聊天记录'}
        className="min-h-48 max-h-[445px] space-y-4 overflow-y-auto border-y border-line bg-inset px-4 py-4 sm:px-5"
      >
        {!history.length && <Empty>还没有谈话。可以先聊聊训练、体能或出场安排。</Empty>}
        {history.map((entry, index) => {
          const coach = <Bubble author="教练" text={entry.coachReply} own />
          const source = entry.aiGenerated == null ? '' : entry.aiGenerated ? ' · Codex' : ' · 本地模拟'
          const player = <Bubble author={name + source} text={entry.playerStatement} />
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
          <MessageForm name={name} {...actions} />
          <RecordConversation {...actions} />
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
