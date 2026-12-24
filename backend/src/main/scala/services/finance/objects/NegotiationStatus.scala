package services.finance.objects

import io.circe.{Decoder, Encoder}

enum NegotiationStatus:
  case Asking, Counter, Rejected, Accepted

object NegotiationStatus:
  given Encoder[NegotiationStatus] = Encoder.encodeString.contramap(_.toString)
  given Decoder[NegotiationStatus] = Decoder.decodeString.emap(s =>
    values.find(_.toString == s).toRight("Unknown negotiation status"))
