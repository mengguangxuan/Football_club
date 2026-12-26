package services.system.api

import services.ai.objects.AIError

trait DeferredRead[A] extends DeferredQuery[AIError, A]
