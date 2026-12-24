package services.ai.objects

enum AIError:
  case Disabled, Busy, Timeout, InvalidRequest, InvalidOutput
  case Unavailable, Authentication, RateLimited, Transient, Failed
