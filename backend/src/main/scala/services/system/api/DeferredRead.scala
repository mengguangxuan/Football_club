package services.system.api

import cats.effect.IO
import services.ai.objects.AIError
import services.career.objects.CareerError
import services.timeline.objects.ReadAt

/** Prepare immutable input on the database connection. The delayed computation must not capture it. */
trait DeferredRead[A] extends APIMessage[Either[CareerError, IO[Either[AIError, A]]]]:
  def at: ReadAt
