package services.timeline.objects

/** A revision in an open transaction. Call ValidateStepMessage before a nested write. */
final class WriteStep private[timeline] (
    private[timeline] val operation: Operation.Pending,
    val at: ReadAt
):
  def base: ReadAt = operation.base
