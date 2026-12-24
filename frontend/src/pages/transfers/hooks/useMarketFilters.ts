import { useState } from 'react'
import type { MarketSort } from '../functions/market'

export function useMarketFilters() {
  const [name, setName] = useState('')
  const [league, setLeague] = useState('')
  const [club, setClub] = useState('')
  const [position, setPosition] = useState('')
  const [metric, setMetric] = useState<MarketSort>('expensive')
  const [within, limit] = useState(false)
  const [id, select] = useState('')
  return { name, setName, league, setLeague, club, setClub, position, setPosition, metric, setMetric, within, limit, id, select }
}
