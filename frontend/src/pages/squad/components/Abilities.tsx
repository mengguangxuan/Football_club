import type { Athlete } from '@/objects/athlete/athlete/Athlete'

const abilityLabels: Record<keyof Athlete['attributes'], string> = {
  physical_balance: '平衡',
  physical_reaction: '反应',
  physical_acceleration: '加速',
  physical_velocity: '速度',
  physical_stamina: '耐力',
  physical_agility: '敏捷',
  physical_shotpower: '射门力量',
  technical_standingtackle: '抢断',
  technical_slidingtackle: '铲球',
  technical_ballcontrol: '控球',
  technical_dribble: '盘带',
  technical_shortpass: '短传',
  technical_highpass: '高球',
  technical_header: '头球*',
  technical_shot: '射门',
  technical_volley: '凌空抽射',
  mental_calmness: '冷静',
  mental_workrate: '投入',
  mental_resilience: '韧性*',
  mental_defensivepositioning: '防守站位',
  mental_offensivepositioning: '进攻站位*',
  mental_vision: '视野',
}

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
