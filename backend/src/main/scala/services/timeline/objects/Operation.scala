package services.timeline.objects

import java.sql.Connection
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}

/** Internal only, never decoded from a request. */
sealed trait Operation

object Operation:
  final case class Replay(receipt: WorldUpdate) extends Operation
  final class Pending private[timeline] (
      val write: WorldWrite,
      val base: ReadAt,
      private[timeline] val key: String,
      private[timeline] val connection: Connection,
      private[timeline] val calendar: Boolean
  ) extends Operation
