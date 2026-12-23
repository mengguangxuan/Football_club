import type { ClubOption } from '@/objects/accounts/apiTypes/ClubOption'
import type { ReadAt } from '@/objects/timeline/ReadAt'
import type { ReactNode } from 'react'
import { navigate, type DeskPage } from '@/navigation'
import { Navigation, pageTitles } from './Navigation'
import { DeskHeader, DeskHeading } from './DeskHeader'
import { DeskNotice } from './DeskNotice'
import { CareerLoadStatus } from './CareerLoadStatus'
import { CareerContext } from './career'
import { useLineupDraft } from './useLineupDraft'
import { useWorldWrite } from './useWorldWrite'
import { useReadAt } from './useReadAt'

interface Props {
  children: ReactNode
  page: DeskPage
  analysis: boolean
  worldId: string
  club: ClubOption
  league: string
  signOut: () => void
  chooseClub: () => void
}

export function CareerLayout(props: Props) {
  const { load, retry, update } = useReadAt(props.worldId)
  if (load.status !== 'ready') return <CareerLoadStatus {...props} load={load} retry={retry} />
  return <CareerPages {...props} at={load.at} update={update} />
}

function CareerPages({
  club,
  page,
  analysis,
  children,
  at,
  update,
  signOut,
  league,
}: Props & {
  at: ReadAt
  update: (next: ReadAt) => void
}) {
  const { run, busy, notice, dismiss, pending } = useWorldWrite(at, update)
  const draft = useLineupDraft()
  const title = analysis ? '比赛复盘' : pageTitles[page]
  return (
    <CareerContext.Provider value={{ at, team: club.id, busy: busy || !!pending, run, draft }}>
      <div className="mx-auto grid min-h-dvh max-w-[1920px] md:grid-cols-[218px_minmax(0,1fr)]">
        <Navigation club={club.name} teamId={club.id} page={page} onNavigate={navigate} />
        <main className="min-w-0">
          <DeskHeader club={club.name} title={title} at={at.instant} busy={busy} signOut={signOut} />
          <div className="mx-auto max-w-[1480px] px-5 pt-6 pb-10 sm:px-8">
            <DeskHeading seasonName={league} title={title} busy={busy} />
            {notice && <DeskNotice notice={notice} dismiss={dismiss} />}
            {pending && (
              <button className="secondary mb-4" disabled={busy} onClick={pending}>
                重新确认进度
              </button>
            )}
            {children}
          </div>
        </main>
      </div>
    </CareerContext.Provider>
  )
}
