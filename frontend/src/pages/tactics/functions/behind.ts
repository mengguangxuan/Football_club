import type { CoachTactic } from '@/objects/tactics/directives/CoachTactic'

export const behindId = 'preset-run-in-behind-v1'

export function behindPair(entries: CoachTactic[] = []) {
  const entry = entries.find((item) => item.id === behindId)
  function player(index: number) {
    const target = entry?.rules[index]?.target
    return target && 'Players' in target ? target.Players.ids[0] ?? '' : ''
  }
  return { passer: player(0), runner: player(1) }
}

export function behindEntry(passer: string, runner: string): CoachTactic {
  const who = { Players: { ids: [passer] } }
  return {
    id: behindId,
    name: '直塞打身后',
    instruction: '传球人多尝试直塞，他持球时指定队友积极前插。',
    rules: [
      {
        target: who,
        instruction: { WithBall: { action: 'ThroughBall', phase: null } },
        tendency: 'Often',
        score: null,
      },
      {
        target: { Players: { ids: [runner] } },
        instruction: {
          Support: {
            action: { Run: { kind: 'RunInBehind' } },
            when: {
              phase: null,
              self: { side: null, within: null },
              carrier: { who, minimums: [] },
            },
          },
        },
        tendency: 'Often',
        score: null,
      },
    ],
    runLimits: [],
  }
}
