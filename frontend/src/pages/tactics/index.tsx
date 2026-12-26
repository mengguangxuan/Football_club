import { useState } from 'react'
import { Editor } from './components/Editor'
import { useCareer } from '@/layouts/career'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { selectionAt, fixturesAt } from '@/layouts/queries'
export function Tactics() {
  const { at, team, draft } = useCareer()
  // 保存会重新加载战术版本，尚未采纳的原话留在本页继续修改。
  const [instruction, setInstruction] = useState('')
  const query = useQuery(JSON.stringify([at, team]), async () => {
    const [selection, { fixture }] = await Promise.all([selectionAt(at, team), fixturesAt(at, team)])
    return { ...selection, fixture }
  }, true) // 推进演练时间时保持草稿、站位和两组回放。
  return (
    <QueryView query={query}>
      {({ roster, squad, tactic, fixture }) => (
        <Editor
          instruction={instruction}
          setInstruction={setInstruction}
          roster={roster}
          tactic={tactic}
          {...draft(team, fixture, roster, squad.available, tactic)}
          key={tactic.id + tactic.version}
          fixture={fixture}
        />
      )}
    </QueryView>
  )
}
