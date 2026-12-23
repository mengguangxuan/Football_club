import type { TrainingContent } from '@/objects/training/training/TrainingContent'
export const trainingLabel = (content: TrainingContent) =>
  'Foundation' in content
    ? {
        Recovery: '恢复训练',
        Conditioning: '体能训练',
        Technique: '技术训练',
      }[content.Foundation.exercise]
    : {
        BuildUp: '后场出球',
        Overlap: '边路套上',
        CoverTransition: '丢球后补位',
      }[content.Tactical.exercise]
