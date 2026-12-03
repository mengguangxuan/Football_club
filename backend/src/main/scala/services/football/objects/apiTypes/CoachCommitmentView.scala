package services.football.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.football.objects.{CoachConversation, CommitmentStatus}

final case class CoachCommitmentView(conversation: CoachConversation, starts: Int, status: CommitmentStatus)

object CoachCommitmentView:
  given Encoder[CoachCommitmentView] = deriveEncoder
  given Decoder[CoachCommitmentView] = deriveDecoder
