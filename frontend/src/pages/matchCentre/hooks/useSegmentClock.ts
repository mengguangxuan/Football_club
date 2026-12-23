import { useEffect, useState } from 'react'

export function useSegmentClock(from: number, end: number, speed: number, finish: () => void) {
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
    const timer = setInterval(() => {
      const now = performance.now()
      const elapsed = now - last
      last = now
      setMs((t) => Math.min(end, t + elapsed * 3 * speed))
    }, 40)
    return () => clearInterval(timer)
  }, [paused, end, speed])
  useEffect(() => {
    if (paused || ms < end) return
    const timer = setTimeout(finish, 160)
    return () => clearTimeout(timer)
  }, [ms, end, finish, paused])
  return { ms, paused, toggle: () => pause((v) => !v) }
}
