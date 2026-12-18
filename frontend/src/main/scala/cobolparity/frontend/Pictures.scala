package cobolparity.frontend

import cobolparity.ir.{AlphanumericType, DataType, NumericType}

/** Turns a picture string into a data type. Letters count the same in either case. */
private[frontend] object Pictures:
  /** The most digits GnuCOBOL gives a numeric item. */
  private val MaxDigits = 38

  // A symbol and how often it is repeated: 9, 9(5). GnuCOBOL takes up to nine digits of count.
  private val Repeated = raw"[X9](?:\((\d{1,9})\))?".r
  private val Alphanumeric = raw"(?:X(?:\(\d{1,9}\))?)+".r
  private val Numeric = raw"(S?)((?:9(?:\(\d{1,9}\))?)*)(?:V((?:9(?:\(\d{1,9}\))?)*))?".r

  def dataType(picture: Token.Picture): DataType =
    val text = picture.upper
    def reject(construct: String): Nothing = unsupported(construct, picture.line)
    text match
      case Alphanumeric() if counts(text).forall(_ > 0) =>
        val length = counts(text).sum
        if length > DataDivision.MaxSize then reject(DataDivision.TooLarge)
        AlphanumericType(length.toInt)
      case Numeric(sign, whole, fraction) if counts(text).nonEmpty && counts(text).forall(_ > 0) =>
        val scale = counts(Option(fraction).getOrElse("")).sum
        val digits = counts(whole).sum + scale
        if digits > MaxDigits then reject(s"numeric item with more than $MaxDigits digits")
        NumericType(digits.toInt, scale.toInt, sign.nonEmpty)
      case _ => reject(problem(text))

  /** How often each X or 9 stands for itself, in order. */
  private def counts(symbols: String): Seq[Long] =
    Repeated.findAllMatchIn(symbols).map(m => Option(m.group(1)).fold(1L)(_.toLong)).toSeq

  /** Names a picture outside the subset. */
  private def problem(text: String): String =
    val symbols = text.replaceAll(raw"\(\d+\)", "").toSet
    def only(allowed: String) = symbols.forall(allowed.contains(_))
    if symbols('A') && only("AX9") then s"alphabetic picture $text"
    else if symbols == Set('X', '9') then s"picture $text, which mixes X and 9"
    else if symbols('P') && only("S9VP") then s"scaled picture $text (symbol P)"
    else if only("N") then s"national picture $text"
    else if only("9VPSAXZ*+-,./B0$CRD") && (symbols.exists("Z*+-,./B0$".contains(_)) || text.endsWith("CR")) then
      s"edited picture $text"
    else s"picture $text"
