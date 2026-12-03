import { ApiMessage } from '../ApiMessage'
import type { CareerUpdate, CareerWrite, TrainingContent } from './objects/career'

type Request = { write: CareerWrite; trainingId: string; teamId: string; startsAt: string; endsAt: string; content: TrainingContent; participants: string[] }

export class ScheduleTrainingApi extends ApiMessage<Request, CareerUpdate> {
  constructor(payload: Request) {
    super('ScheduleTrainingMessage', payload)
  }
}
