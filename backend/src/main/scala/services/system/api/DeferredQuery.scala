package services.system.api

import cats.effect.IO
import services.career.objects.CareerError
import services.timeline.objects.ReadAt

/** Resolve and validate the read version in a short transaction, then run a database-free job. */
trait DeferredQuery[E, A] extends APIMessage[Either[CareerError, IO[Either[E, A]]]]:
  def at: ReadAt
