import type { Athlete } from '@/objects/athlete/athlete/Athlete'

export const abilityLabels: Record<keyof Athlete['attributes'], string> = {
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

const attributes = new Map(Object.entries(abilityLabels).map(([key, label]) =>
  [key.split('_')[1], label.replace('*', '')]))
export const attributeName = (key: string) => attributes.get(key === 'Dribbling' ? 'dribble' : key.toLowerCase()) ?? key
