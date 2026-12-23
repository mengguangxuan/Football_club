import { PanelHeader } from '@/ui/career/PanelHeader'
import { type TrainingPlanProps, type Exercise } from '@/pages/training/objects/TrainingPlanProps'
import { localInput } from '@/pages/training/functions/trainingTime'
import { useTrainingForm } from '@/pages/training/hooks/useTrainingForm'
import { Participants } from '@/pages/training/components/Participants'
import { TrainingHistory } from '@/pages/training/components/TrainingHistory'

export function TrainingPlan(props: TrainingPlanProps) {
  const { at, busy, roster, tactic } = props
  const form = useTrainingForm(props)
  const { exercise, setExercise, from, to, setStartsAt, setEndsAt, valid, scheduleTraining } = form
  return (
    <div className="grid items-start gap-5 xl:grid-cols-2">
      <section className="panel">
        <PanelHeader title="安排训练" description="日程采用上海时间。推进日历后结算到期的训练。" />
        <form
          className="space-y-4 px-5 pb-5"
          onSubmit={(event) => {
            event.preventDefault()
            void scheduleTraining()
          }}
        >
          <label className="space-y-1 text-sm text-muted">
            <span>训练内容</span>
            <select
              className="field"
              value={exercise}
              onChange={(event) => setExercise(event.target.value as Exercise)}
            >
              <optgroup label="基础训练">
                <option value="Recovery">恢复训练</option>
                <option value="Conditioning">体能训练</option>
                <option value="Technique">技术训练</option>
              </optgroup>
              <optgroup label="战术适配" disabled={!tactic}>
                <option value="BuildUp">后场出球</option>
                <option value="Overlap">边路套上</option>
                <option value="CoverTransition">丢球后补位</option>
              </optgroup>
            </select>
          </label>
          <div className="grid gap-3 sm:grid-cols-2">
            <label className="space-y-1 text-sm text-muted">
              开始
              <input
                className="field"
                type="datetime-local"
                required
                min={localInput(at.instant)}
                value={from}
                onChange={(event) => setStartsAt(event.target.value)}
              />
            </label>
            <label className="space-y-1 text-sm text-muted">
              结束
              <input
                className="field"
                type="datetime-local"
                required
                min={from}
                value={to}
                onChange={(event) => setEndsAt(event.target.value)}
              />
            </label>
          </div>
          <Participants form={form} roster={roster} tactic={tactic} />
          <button className="primary" disabled={busy || !valid}>
            加入训练日程
          </button>
        </form>
      </section>
      <TrainingHistory {...props} />
    </div>
  )
}
