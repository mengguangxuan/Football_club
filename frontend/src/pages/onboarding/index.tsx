import { useEffect, useState } from 'react'
import { ChooseClubApi } from '../../apis/accounts/ChooseClubApi'
import { GetAccountApi } from '../../apis/accounts/GetAccountApi'
import { ListClubsApi } from '../../apis/accounts/ListClubsApi'
import { LoginApi } from '../../apis/accounts/LoginApi'
import { LogoutApi } from '../../apis/accounts/LogoutApi'
import { RegisterApi } from '../../apis/accounts/RegisterApi'
import { type Account, type ClubLeague, type ClubOption, ambitionNames, leagueNames } from '../../apis/accounts/objects/account'
import { ApiError } from '../../apis/ApiMessage'
import { saveSession, sessionToken } from '../../apis/session'
import { CoachDesk } from '../coachDesk'
import { Crest } from '../coachDesk/components/Visuals'

type Phase =
  | { stage: 'loading' }
  | { stage: 'credentials' }
  | { stage: 'catalog'; account: Account }
  | { stage: 'clubs'; account: Account; clubs: ClubOption[]; selecting: boolean }

const messageOf = (error: unknown) => error instanceof Error ? error.message : '请求未完成，请重试。'

export function Onboarding() {
  const [phase, setPhase] = useState<Phase>({ stage: 'loading' })
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function loadCatalog(account: Account) {
    setPhase({ stage: 'catalog', account })
    setError('')
    try {
      const clubs = await new ListClubsApi().send()
      setPhase({ stage: 'clubs', account, clubs, selecting: !account.clubId })
    } catch (reason) {
      setError(messageOf(reason))
    }
  }

  useEffect(() => {
    const expired = () => { setError('登录已过期，请重新登录。'); setPhase({ stage: 'credentials' }) }
    window.addEventListener('touchline:session-expired', expired)
    if (!sessionToken()) setPhase({ stage: 'credentials' })
    else void new GetAccountApi().send().then(loadCatalog, reason => {
      if (!(reason instanceof ApiError) || reason.status !== 401) setError(messageOf(reason))
      setPhase({ stage: 'credentials' })
    })
    return () => window.removeEventListener('touchline:session-expired', expired)
  }, [])

  async function authenticate(mode: 'login' | 'register', username: string, password: string) {
    setBusy(true)
    setError('')
    saveSession(null)
    try {
      const payload = { username, password }
      const session = await (mode === 'login' ? new LoginApi(payload) : new RegisterApi(payload)).send()
      saveSession(session.token)
      await loadCatalog(session.account)
    } catch (reason) {
      setError(messageOf(reason))
    } finally {
      setBusy(false)
    }
  }

  async function signOut() {
    setBusy(true)
    try {
      await new LogoutApi().send()
    } catch (reason) {
      if (!(reason instanceof ApiError) || reason.status !== 401) {
        setError(messageOf(reason))
        return
      }
    } finally {
      setBusy(false)
    }
    saveSession(null)
    setError('')
    setPhase({ stage: 'credentials' })
  }

  async function choose(clubId: string) {
    if (phase.stage !== 'clubs') return
    setBusy(true)
    setError('')
    try {
      const account = await new ChooseClubApi({ clubId }).send()
      setPhase({ ...phase, account, selecting: false })
    } catch (reason) {
      setError(messageOf(reason))
    } finally {
      setBusy(false)
    }
  }

  const club = phase.stage === 'clubs' ? phase.clubs.find(entry => entry.id === phase.account.clubId) : undefined
  if (phase.stage === 'clubs' && club && !phase.selecting) {
    return <>
      {error && <div role="alert" className="bg-[#352730] px-4 py-2 text-center text-rose-action">{error}</div>}
      <CoachDesk key={phase.account.id} worldId={phase.account.id} league={leagueNames[club.league]}
        chooseClub={() => setPhase({ ...phase, selecting: true })} signOut={() => void signOut()} />
    </>
  }

  return <main className="mx-auto min-h-dvh max-w-6xl px-5 py-8 sm:px-10">
    <header className="mb-10 flex items-center justify-between gap-3">
      <div className="flex items-center gap-3"><span className="grid size-10 place-items-center rounded-lg bg-accent text-xl font-black text-ink">边</span>
        <span className="font-black tracking-wider">边线</span></div>
      {('account' in phase) && <button className="secondary" disabled={busy} onClick={() => void signOut()}>退出登录</button>}
    </header>
    {error && <p role="alert" className="mb-5 rounded-lg border border-rose-action/50 bg-[#352730] p-3 text-sm text-rose-action">{error}</p>}
    {phase.stage === 'credentials' && <Credentials busy={busy} authenticate={authenticate} />}
    {phase.stage === 'clubs' && <ClubPicker clubs={phase.clubs} busy={busy} choose={choose} />}
    {phase.stage === 'loading' && <p role="status" className="text-muted">正在恢复登录…</p>}
    {phase.stage === 'catalog' && (error
      ? <button className="primary" onClick={() => void loadCatalog(phase.account)}>重新读取俱乐部名单</button>
      : <p role="status" className="text-muted">正在读取俱乐部名单…</p>)}
  </main>
}

function Credentials({ busy, authenticate }: {
  busy: boolean; authenticate: (mode: 'login' | 'register', username: string, password: string) => Promise<void>
}) {
  const [mode, setMode] = useState<'login' | 'register'>('login')
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  return <div className="grid items-stretch gap-6 lg:grid-cols-[1.25fr_1fr]">
    <section className="pitch-turf relative flex min-h-52 items-center overflow-hidden rounded-2xl border border-line p-8 sm:p-12">
      <div className="pointer-events-none absolute inset-[8%] rounded-sm border border-white/20" aria-hidden />
      <div className="pointer-events-none absolute top-1/2 right-[10%] size-36 -translate-y-1/2 rounded-full border border-white/20" aria-hidden />
      <h1 className="relative text-3xl leading-tight font-black sm:text-5xl">你的执教生涯</h1>
    </section>
    <section className="panel p-6 sm:p-8">
      <h2 className="mb-5 text-xl font-bold">{mode === 'login' ? '登录' : '创建账号'}</h2>
      <form className="space-y-4" onSubmit={event => { event.preventDefault(); void authenticate(mode, username, password) }}>
        <label className="block space-y-1 text-sm text-muted">用户名
          <input className="field" autoComplete="username" value={username} onChange={event => setUsername(event.target.value)}
            required minLength={3} maxLength={24} pattern="[A-Za-z0-9_]{3,24}" />
        </label>
        <label className="block space-y-1 text-sm text-muted">密码
          <input className="field" type="password" autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
            value={password} onChange={event => setPassword(event.target.value)} required minLength={8} maxLength={128} />
        </label>
        <button className="primary w-full" disabled={busy}>{busy ? '处理中…' : mode === 'login' ? '登录' : '创建账号'}</button>
      </form>
      <button className="secondary mt-4 w-full" type="button" disabled={busy}
        onClick={() => { setMode(mode === 'login' ? 'register' : 'login'); setPassword('') }}>
        {mode === 'login' ? '注册新账号' : '返回登录'}
      </button>
    </section>
  </div>
}

function ClubPicker({ clubs, busy, choose }: { clubs: ClubOption[]; busy: boolean; choose: (id: string) => Promise<void> }) {
  const openLeagues = new Set(clubs.filter(club => club.available).map(club => club.league))
  const leagues = Object.keys(leagueNames) as ClubLeague[]
  const [league, setLeague] = useState<ClubLeague>(() => leagues.find(value => openLeagues.has(value)) ?? 'PremierLeague')
  const [selected, setSelected] = useState('')
  const current = clubs.find(club => club.id === selected && club.league === league && club.available)
  return <section>
    <h1 className="text-3xl font-black">选择执教俱乐部</h1>
    <div className="my-6 flex flex-wrap gap-2" aria-label="联赛">
      {leagues.map(value => <button key={value} type="button" aria-pressed={league === value} disabled={busy}
        className={league === value ? 'primary' : 'secondary'} onClick={() => { setLeague(value); setSelected('') }}>
        {leagueNames[value]}{openLeagues.has(value) ? '' : ' · 暂未开放'}
      </button>)}
    </div>
    {openLeagues.has(league) ? <>
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        {clubs.filter(club => club.league === league).map(club => <button key={club.id} type="button"
          aria-pressed={selected === club.id} disabled={busy || !club.available}
          className={`panel flex items-center gap-3 p-4 text-left transition enabled:hover:border-accent disabled:opacity-60 ${selected === club.id ? 'border-accent bg-accent-soft' : ''}`}
          onClick={() => setSelected(club.id)}>
          <Crest id={club.id} />
          <span><span className="block font-semibold">{club.name}</span>
            <span className="text-sm text-muted">{club.available ? ambitionNames[club.ambition] : '球队暂未开放'}</span></span>
        </button>)}
      </div>
      <button className="primary mt-6" type="button" disabled={busy || !current} onClick={() => current && void choose(current.id)}>
        {busy ? '正在创建…' : current ? '开始执教' + current.name : '选择球队后开始执教'}
      </button>
    </> : <p role="status" className="panel p-5">{leagueNames[league]}暂未开放，缺少开局数据。</p>}
  </section>
}
