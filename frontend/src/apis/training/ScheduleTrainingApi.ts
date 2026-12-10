import { ApiMessage } from '../ApiMessage'
import type { CareerUpdate, CareerWrite } from '../career/objects/career'
import type { TrainingContent } from './objects/training'

type Request = { write: CareerWrite; trainingId: string; teamId: string; startsAt: string; endsAt: string; content: TrainingContent; participants: string[] }

export class ScheduleTrainingApi extends ApiMessage<Request, CareerUpdate> {
  constructor(payload: Request) {
    super('ScheduleTrainingMessage', payload)
  }
}
