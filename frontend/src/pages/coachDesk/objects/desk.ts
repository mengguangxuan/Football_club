import type { ApiMessage } from '../../../apis/ApiMessage'
import type { CareerSnapshot, CareerUpdate, CareerWrite } from '../../../apis/career/objects/career'

export type DeskPage = 'overview' | 'match' | 'squad' | 'tactics' | 'training' | 'room'
export type LoadState =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'unavailable' }
  | { status: 'ready'; snapshot: CareerSnapshot }
export type Notice = { tone: 'success' | 'error'; message: string }
export type Command = (request: CareerWrite) => ApiMessage<unknown, CareerUpdate>
export type Transaction = (command: Command) => Promise<CareerUpdate>
export type Run = (work: (send: Transaction) => Promise<unknown>, success: string) => Promise<boolean>
