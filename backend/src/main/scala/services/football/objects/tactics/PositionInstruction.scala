package services.football.objects

import io.circe.{Decoder, DecodingFailure, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.util.Locale

final case class PositionInstruction(
  slotId: String,
  inPossession: InPossessionRole,
  outOfPossession: OutOfPossessionRole
)

object PositionInstruction:
  given Encoder[PositionInstruction] = deriveEncoder
  private val currentDecoder: Decoder[PositionInstruction] = deriveDecoder
  given Decoder[PositionInstruction] = Decoder.instance { cursor =>
    if cursor.keys.exists(_.exists(key => key == "inPossession" || key == "outOfPossession")) then currentDecoder(cursor)
    else
      for
        slot <- cursor.get[String]("slotId")
        duty <- cursor.get[String]("duty")
        instruction <- duty.trim.toLowerCase(Locale.ROOT) match
          case "hold" => Right(PositionInstruction(slot, InPossessionRole.HoldPosition, OutOfPossessionRole.MaintainShape))
          case "support" => Right(PositionInstruction(slot, InPossessionRole.OfferSupport, OutOfPossessionRole.MaintainShape))
          case "overlap" => Right(PositionInstruction(slot, InPossessionRole.Overlap, OutOfPossessionRole.MaintainShape))
          case "cover" => Right(PositionInstruction(slot, InPossessionRole.OfferSupport, OutOfPossessionRole.Cover))
          case "runbehind" => Right(PositionInstruction(slot, InPossessionRole.RunBehind, OutOfPossessionRole.MaintainShape))
          case _ => Left(DecodingFailure(s"Unknown legacy duty: $duty", cursor.history))
      yield instruction
  }
