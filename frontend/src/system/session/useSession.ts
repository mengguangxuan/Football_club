import type { Account } from '@/objects/accounts/Account'
import { ChooseClubApi } from '@/apis/accounts/ChooseClubApi'
import type { ClubOption } from '@/objects/accounts/apiTypes/ClubOption'
import { GetAccountApi } from '@/apis/accounts/GetAccountApi'
import { ListClubsApi } from '@/apis/accounts/ListClubsApi'
import { LoginApi } from '@/apis/accounts/LoginApi'
import { LogoutApi } from '@/apis/accounts/LogoutApi'
import { RegisterApi } from '@/apis/accounts/RegisterApi'
import { ApiError } from '../api/ApiMessage'
import { saveSession, sessionToken } from './session'
import { useEffect, useState } from 'react'
import type { AuthMode, OnboardingPhase } from './auth'

const messageOf = (error: unknown) => (error instanceof Error ? error.message : '请求未完成，请重试。')

function phaseWithCatalog(account: Account, clubs: ClubOption[]): OnboardingPhase {
  const club = clubs.find((entry) => entry.id === account.clubId)
  return club ? { stage: 'career', account, clubs, club } : { stage: 'clubs', account, clubs }
}

export function useSession() {
  const [phase, setPhase] = useState<OnboardingPhase>({ stage: 'loading' })
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function loadCatalog(account: Account) {
    setPhase({ stage: 'catalog', account })
    setError('')
    try {
      const clubs = await new ListClubsApi().send()
      setPhase(phaseWithCatalog(account, clubs))
    } catch (reason) {
      setError(messageOf(reason))
    }
  }

  useEffect(() => {
    const expired = () => {
      setError('登录已过期，请重新登录。')
      setPhase({ stage: 'credentials' })
    }
    window.addEventListener('touchline:session-expired', expired)
    if (!sessionToken()) setPhase({ stage: 'credentials' })
    else
      void new GetAccountApi().send().then(loadCatalog, (reason) => {
        if (!(reason instanceof ApiError) || reason.status !== 401) setError(messageOf(reason))
        setPhase({ stage: 'credentials' })
      })
    return () => window.removeEventListener('touchline:session-expired', expired)
  }, [])

  async function authenticate(mode: AuthMode, username: string, password: string) {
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
    location.hash = '/login'
    setError('')
    setPhase({ stage: 'credentials' })
  }

  async function chooseClub(clubId: string) {
    if (phase.stage !== 'clubs') return
    setBusy(true)
    setError('')
    try {
      const account = await new ChooseClubApi({ clubId }).send()
      location.hash = '/desk'
      setPhase(phaseWithCatalog(account, phase.clubs))
    } catch (reason) {
      setError(messageOf(reason))
    } finally {
      setBusy(false)
    }
  }

  function retryCatalog() {
    if (phase.stage === 'catalog') void loadCatalog(phase.account)
  }

  function showClubPicker() {
    if (phase.stage === 'career') {
      setPhase({ stage: 'clubs', account: phase.account, clubs: phase.clubs })
    }
  }

  return { phase, error, busy, authenticate, signOut, chooseClub, retryCatalog, showClubPicker }
}
