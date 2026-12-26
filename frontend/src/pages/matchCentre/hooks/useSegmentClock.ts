import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import { goalBetween } from '../functions/scoring'
import { useEffect, useState } from 'react'

export function useSegmentClock(from: number, end: number, speed: number, finish: () => void, detail: DetailedMatch) {
  const [ms, setMs] = useState(from)
  const [paused, pause] = useState(document.hidden)
  useEffect(() => {
    const onVisibility = () => {
      if (document.hidden) pause(true)
    }
    document.addEventListener('visibilitychange', onVisibility)
    return () => document.removeEventListener('visibilitychange', onVisibility)
  }, [])
  useEffect(() => {
    if (paused) return
    let last = performance.now()
    let cursor = ms
    let holdUntil = 0
    const timer = setInterval(() => {
      const now = performance.now()
      const elapsed = now - last
      last = now
      if (now < holdUntil) return
      const next = Math.min(end, cursor + elapsed * 3 * speed)
      const goal = goalBetween(detail, cursor, next)
      cursor = goal?.clock.matchTimeMs ?? next
      if (goal) holdUntil = now + 1700
      setMs(cursor)
    }, 40)
    return () => clearInterval(timer)
  }, [paused, end, speed, detail])
  useEffect(() => {
    if (paused || ms < end) return
    const timer = setTimeout(finish, goalBetween(detail, end - 1, end) ? 1800 : 160)
    return () => clearTimeout(timer)
  }, [ms, end, finish, paused, detail])
  return { ms, paused, toggle: () => pause((v) => !v) }
}
