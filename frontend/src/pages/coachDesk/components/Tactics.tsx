import { useState } from 'react'
import { ChangeMatchPlanApi } from '../../../apis/football/ChangeMatchPlanApi'
import { SaveTacticApi } from '../../../apis/football/SaveTacticApi'
import type { Fixture, InPossessionRole, Lineup, OutOfPossessionRole, Tactic } from '../../../apis/football/objects/match'
import type { Athlete } from '../../../apis/football/objects/squad'
import { detailsOf, formationMarkers, live, positionLabels } from '../functions/football'
import type { Run } from '../objects/desk'
import { Empty, PanelHeader, Pitch } from './Visuals'

type Phase = 'inPossession' | 'outOfPossession'
type Option<T extends string> = readonly [T, string]
const labels = {
  mentality: [['Cautious', '稳健'], ['Balanced', '均衡'], ['Attacking', '进取']] as const,
  width: [['Narrow', '收窄'], ['Standard', '标准'], ['Wide', '拉宽']] as const,
  passing: [['Short', '短传'], ['Mixed', '混合传球'], ['Direct', '直接向前']] as const,
  focus: [['Balanced', '均衡推进'], ['Left', '主攻左路'], ['Centre', '主攻中路'], ['Right', '主攻右路'], ['Flanks', '主攻两翼']] as const,
  block: [['High', '高位防线'], ['Mid', '中位防线'], ['Low', '低位防线']] as const,
  press: [['OnReception', '接球时逼抢'], ['WideReception', '边路接球时逼抢'], ['HoldShape', '保持阵型']] as const,
  regain: [['Counter', '夺回后反击'], ['Retain', '夺回后控球']] as const,
  loss: [['CounterPress', '丢球后反抢'], ['Regroup', '丢球后回撤']] as const,
  on: [['HoldPosition', '保持站位'], ['OfferSupport', '提供接应'], ['Overlap', '套边'], ['RunBehind', '前插']] as const,
  off: [['MaintainShape', '保持阵型'], ['Press', '主动上抢'], ['Cover', '补位']] as const,
}

export function Tactics({ tactic, lineup, roster, fixture, teamId, busy, run, isNew }: {
  tactic: Tactic; lineup?: Lineup; roster: Athlete[]; fixture?: Fixture; teamId: string; busy: boolean; run: Run; isNew: boolean
}) {
  const [draft, setDraft] = useState(tactic)
  const [phase, setPhase] = useState<Phase>('inPossession')
  const [slotId, setSlot] = useState(tactic.formation.slots[0]?.id ?? '')
  const instruction = draft.positions.find(item => item.slotId === slotId)
  const currentSlot = draft.formation.slots.find(item => item.id === slotId)
  const detail = fixture && live(fixture) ? detailsOf(fixture) : undefined
  const active = [...(detail?.plans ?? [])].reverse().find(plan => plan.teamId === teamId)
  const applyLive = active && detail?.simulation !== 'Grf'
  const changed = JSON.stringify(draft) !== JSON.stringify(tactic)
  const valid = draft.formation.slots.every(slot => [slot.inPossession, slot.outOfPossession]
    .every(point => [point.x, point.y].every(value => Number.isFinite(value) && value >= 0 && value <= 100)))

  function changeRole(on: InPossessionRole, off: OutOfPossessionRole) {
    setDraft(previous => ({ ...previous, positions: [...previous.positions.filter(item => item.slotId !== slotId),
      { slotId, inPossession: on, outOfPossession: off }] }))
  }
  function changePoint(axis: 'x' | 'y', value: number) {
    setDraft(previous => ({ ...previous, formation: {
      slots: previous.formation.slots.map(slot => slot.id === slotId
        ? { ...slot, [phase]: { ...slot[phase], [axis]: value } } : slot),
    } }))
  }
  async function save() {
    if (!valid) return
    const next = { ...draft, version: isNew ? 1 : tactic.version + 1 }
    await run(async send => {
      await send(write => new SaveTacticApi({ write, tactic: next }))
      if (applyLive && active && fixture) {
        await send(write => new ChangeMatchPlanApi({
          write, matchId: fixture.id, teamId,
          selection: { tacticId: next.id, tacticVersion: next.version, lineup: active.lineup },
        }))
      }
    }, applyLive ? '战术已保存并在本场生效。' : '战术方案已保存。')
  }

  return <div className="grid items-start gap-5 xl:grid-cols-[1.4fr_1fr]">
    <section className="panel">
      <PanelHeader title="站位与职责" description={isNew ? '新战术' : '当前版本 V' + tactic.version}
        action={<div className="flex rounded-lg border border-line bg-inset p-1">
          {(['inPossession', 'outOfPossession'] as const).map(value => <button type="button" key={value} aria-pressed={phase === value}
            className={`rounded-md px-3 py-1.5 text-sm ${phase === value ? 'bg-panel font-semibold text-accent' : 'text-muted'}`} onClick={() => setPhase(value)}>
            {value === 'inPossession' ? '有球' : '无球'}
          </button>)}
        </div>} />
      <div className="space-y-4 px-5 pb-5">
        <Pitch markers={lineup ? formationMarkers(draft, lineup, roster, phase) : draft.formation.slots.map((slot, index) => ({
          id: slot.id, label: slot.id, number: index + 1, point: slot[phase], side: 'home',
        }))} />
        {currentSlot ? <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
          <Select label="阵型槽位" value={slotId} options={draft.formation.slots.map(slot => [slot.id, slot.id + ' · ' + positionLabels[slot.position]])}
            onChange={setSlot} />
          <Select label={phase === 'inPossession' ? '有球职责' : '无球职责'}
            value={phase === 'inPossession' ? instruction?.inPossession ?? 'OfferSupport' : instruction?.outOfPossession ?? 'MaintainShape'}
            options={phase === 'inPossession' ? labels.on : labels.off}
            onChange={value => phase === 'inPossession'
              ? changeRole(value as InPossessionRole, instruction?.outOfPossession ?? 'MaintainShape')
              : changeRole(instruction?.inPossession ?? 'OfferSupport', value as OutOfPossessionRole)} />
          {(['x', 'y'] as const).map(axis => <label className="space-y-1 text-sm text-muted" key={axis}>
            <span>{axis === 'x' ? '纵向站位 X' : '横向站位 Y'}</span>
            <input className="field" type="number" min={0} max={100} value={Number.isFinite(currentSlot[phase][axis]) ? currentSlot[phase][axis] : ''}
              onChange={event => changePoint(axis, event.target.valueAsNumber)} />
          </label>)}
        </div> : <Empty>当前阵型没有可配置的槽位。</Empty>}
      </div>
    </section>
    <section className="panel">
      <PanelHeader title="全队指令" />
      <div className="space-y-5 px-5 pb-5">
        <div className="space-y-3 border-b border-line pb-4"><h3 className="eyebrow">球队部署</h3>
          <Select label="攻防心态" value={draft.instructions.mentality ?? 'Balanced'} options={labels.mentality}
            onChange={mentality => setDraft({ ...draft, instructions: { ...draft.instructions, mentality } })} />
          <Select label="阵型宽度" value={draft.instructions.width ?? 'Standard'} options={labels.width}
            onChange={width => setDraft({ ...draft, instructions: { ...draft.instructions, width } })} />
          <label className="flex items-center gap-2 text-sm text-muted">
            <input type="checkbox" className="size-4 accent-accent" checked={draft.instructions.adaptToScore ?? false}
              onChange={event => setDraft({ ...draft, instructions: { ...draft.instructions, adaptToScore: event.target.checked } })} />
            根据比分与时间调整攻防心态
          </label>
        </div>
        <div className="space-y-3 border-b border-line pb-4"><h3 className="eyebrow">有球阶段</h3>
          <Select label="传球方式" value={draft.instructions.inPossession.passing} options={labels.passing}
            onChange={passing => setDraft({ ...draft, instructions: { ...draft.instructions, inPossession: { ...draft.instructions.inPossession, passing } } })} />
          <Select label="推进方向" value={draft.instructions.inPossession.focus} options={labels.focus}
            onChange={focus => setDraft({ ...draft, instructions: { ...draft.instructions, inPossession: { ...draft.instructions.inPossession, focus } } })} />
        </div>
        <div className="space-y-3 border-b border-line pb-4"><h3 className="eyebrow">无球阶段</h3>
          <Select label="防守阵线" value={draft.instructions.outOfPossession.block} options={labels.block}
            onChange={block => setDraft({ ...draft, instructions: { ...draft.instructions, outOfPossession: { ...draft.instructions.outOfPossession, block } } })} />
          <Select label="逼抢时机" value={draft.instructions.outOfPossession.pressing} options={labels.press}
            onChange={pressing => setDraft({ ...draft, instructions: { ...draft.instructions, outOfPossession: { ...draft.instructions.outOfPossession, pressing } } })} />
        </div>
        <div className="space-y-3"><h3 className="eyebrow">攻守转换</h3>
          <Select label="夺回球权" value={draft.instructions.transition.onRegain} options={labels.regain}
            onChange={onRegain => setDraft({ ...draft, instructions: { ...draft.instructions, transition: { ...draft.instructions.transition, onRegain } } })} />
          <Select label="丢失球权" value={draft.instructions.transition.onLoss} options={labels.loss}
            onChange={onLoss => setDraft({ ...draft, instructions: { ...draft.instructions, transition: { ...draft.instructions.transition, onLoss } } })} />
        </div>
        <button className="primary w-full" disabled={busy || !valid || (!changed && !isNew)} onClick={() => void save()}>
          {applyLive ? '保存并应用本场' : active ? '保存供下场使用' : '保存战术'}
        </button>
      </div>
    </section>
  </div>
}

function Select<T extends string>({ label, value, options, onChange }: {
  label: string; value: T; options: readonly Option<T>[]; onChange: (value: T) => void
}) {
  return <label className="space-y-1 text-sm text-muted"><span>{label}</span>
    <select className="field" value={value} onChange={event => onChange(event.target.value as T)}>
      {options.map(([key, title]) => <option key={key} value={key}>{title}</option>)}
    </select>
  </label>
}
