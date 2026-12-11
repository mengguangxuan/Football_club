package services.accounts.objects.apiTypes

import io.circe.{Decoder, Encoder, Json}
import services.accounts.objects.ClubEntry

final case class ClubOption(club: ClubEntry, available: Boolean)

object ClubOption:
  given Encoder.AsObject[ClubOption] = Encoder.AsObject.instance { option =>
    summon[Encoder.AsObject[ClubEntry]].encodeObject(option.club).add("available", Json.fromBoolean(option.available))
  }

  given Decoder[ClubOption] = Decoder.instance { cursor =>
    for
      club <- cursor.as[ClubEntry]
      available <- cursor.get[Boolean]("available")
    yield ClubOption(club, available)
  }
