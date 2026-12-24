import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { ClubFinances } from '@/objects/finance/apiTypes/ClubFinances'

interface Request {
  worldId: CareerId
  revision?: number
}

export class GetClubFinancesApi extends ApiMessage<Request, ClubFinances> {
  constructor(payload: Request) {
    super('GetClubFinancesMessage', payload)
  }
}
