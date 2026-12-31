import { useState } from 'react'
import { useCareer } from '@/layouts/career'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { loadMarket } from './functions/loadMarket'
import { Market } from './components/Market'
import { useMarketFilters } from './hooks/useMarketFilters'
import type { Tab } from './functions/market'
import { SquadDepthPanel } from '@/ui/career/SquadDepthPanel'

function readSaved(key: string): string[] {
  try {
    const ids = JSON.parse(localStorage.getItem(key) ?? '[]')
    return Array.isArray(ids) ? ids.filter(id => typeof id === 'string') : []
  } catch {
    return []
  }
}

export function Transfers() {
  const { at, team } = useCareer()
  const key = JSON.stringify(['transfer-watch', at.worldId, team])
  const [saved, setSaved] = useState(() => readSaved(key))
  const [temporary, setTemporary] = useState(false)
  const [tab, setTab] = useState<Tab>('market')
  const filters = useMarketFilters()
  const query = useQuery(JSON.stringify([at, team]), () => loadMarket(at, team))
  function toggle(id: string) {
    const next = saved.includes(id) ? saved.filter(x => x !== id) : [...saved, id]
    setSaved(next)
    try {
      localStorage.setItem(key, JSON.stringify(next))
      setTemporary(false)
    } catch {
      setTemporary(true)
    }
  }
  return (
    <QueryView query={query}>
      {data => <>
        {temporary && <p role="alert">浏览器无法保存关注名单，本次更改仅在当前页面有效。</p>}
        <SquadDepthPanel roster={data.players.filter(player => player.club.id === team)} />
        <Market {...data} filters={filters} saved={saved} toggle={toggle} tab={tab} setTab={setTab} />
      </>}
    </QueryView>
  )
}
