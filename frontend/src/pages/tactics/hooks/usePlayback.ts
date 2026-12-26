import { useEffect, useState } from 'react'

export function usePlayback(duration: number) {
  const [time, setTime] = useState(0)
  const [speed, setSpeed] = useState(1)
  const [running, setRunning] = useState(false)
  const playing = running && time < duration
  useEffect(() => {
    if (!playing) return
    let prev = performance.now()
    let frame: number
    function tick(now: number) {
      const step = Math.max(0, now - prev) * speed
      prev = now
      setTime((ms) => Math.min(duration, ms + step))
      frame = requestAnimationFrame(tick)
    }
    frame = requestAnimationFrame(tick)
    return () => cancelAnimationFrame(frame)
  }, [playing, speed, duration])

  function seek(ms: number) {
    setRunning(false)
    setTime(ms)
  }
  function toggle() {
    if (time >= duration) setTime(0)
    setRunning(!playing)
  }
  function playFromStart() {
    setTime(0)
    setRunning(true)
  }
  return { time, speed, setSpeed, playing, seek, toggle, playFromStart }
}
