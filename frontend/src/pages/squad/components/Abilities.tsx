import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import { abilityLabels } from '@/ui/career/abilityLabels'

export function Abilities({ player }: { player: Athlete }) {
  return (
    <details className="mt-1 whitespace-normal text-xs font-normal">
      <summary className="cursor-pointer text-accent">基础能力</summary>
      {(['身体', '技术', '精神'] as const).map((name, i) => (
        <div key={name} className="mt-2">
          <strong>{name}</strong>
          <dl className="mt-1 min-w-32 space-y-1">
            {(Object.keys(abilityLabels) as (keyof Athlete['attributes'])[])
              .filter((key) => key.startsWith(['physical_', 'technical_', 'mental_'][i]))
              .map((key) => (
                <div key={key} className="flex justify-between gap-3">
                  <dt className="text-muted">{abilityLabels[key]}</dt>
                  <dd className="font-mono">{Math.round(100 * player.attributes[key])}</dd>
                </div>
              ))}
          </dl>
        </div>
      ))}
      <p className="mt-2 text-muted">* 当前引擎尚未使用</p>
    </details>
  )
}
