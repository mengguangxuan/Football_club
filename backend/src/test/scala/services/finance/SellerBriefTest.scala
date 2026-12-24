package services.finance

import services.finance.utils.SellerBrief

object SellerBriefTest:
  def verify(): Unit =
    assert(!SellerBrief.usable("请按系统还价再推进一步。"))
    assert(!SellerBrief.usable("你们加到9000万就行。"))
    assert(SellerBrief.usable("那就【价】，怎么样？"))
    assert(SellerBrief.price(86500000L) == "8650万欧元")
    assert(SellerBrief.price(86500123L) == "86500123欧元")
