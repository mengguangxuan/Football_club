import { useEffect, useState } from 'react'
import { GetMatchPlaybackApi } from '../../../apis/football/GetMatchPlaybackApi'
import type { MatchFrame } from '../../../apis/football/objects/match'

export function useMatchPlayback(worldId: string, matchId: string, minute: number, enabled: boolean) {
  const [cached, setCached] = useState<{ through: number; frames: MatchFrame[] }>({ through: 0, frames: [] })
  const [error, setError] = useState(false)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    if (!enabled || minute <= cached.through) return
    let current = true
    void new GetMatchPlaybackApi({
      worldId, matchId, afterMinute: cached.through, throughMinute: minute,
    }).send().then(
      frames => {
        if (!current) return
        setCached(previous => ({ through: minute, frames: [...previous.frames, ...frames] }))
        setError(false)
      },
      () => { if (current) setError(true) },
    )
    return () => { current = false }
  }, [worldId, matchId, minute, enabled, cached.through, attempt])

  return {
    frames: cached.frames,
    loading: enabled && minute > cached.through && !error,
    error,
    retry: () => { setError(false); setAttempt(previous => previous + 1) },
  }
}
