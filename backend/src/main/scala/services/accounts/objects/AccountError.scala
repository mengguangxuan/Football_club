package services.accounts.objects

enum AccountError:
  case InvalidInput(message: String)
  case Unauthorized(message: String)
  case Conflict(message: String)
