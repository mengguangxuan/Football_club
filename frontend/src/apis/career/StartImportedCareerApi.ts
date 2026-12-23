import { ApiMessage } from '@/system/api/ApiMessage'

export class StartImportedCareerApi extends ApiMessage<Record<string, never>, boolean> {
  constructor() {
    super('StartImportedCareerMessage', {})
  }
}
