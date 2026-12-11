package services.accounts.objects

private[accounts] final case class AccountCredentials(account: Account, salt: String, hash: String)
