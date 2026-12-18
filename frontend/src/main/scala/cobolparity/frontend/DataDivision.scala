package cobolparity.frontend

import cobolparity.frontend.Token.describe
import cobolparity.ir.{AlphanumericLiteral, AlphanumericType, DataItem, DataType, FigurativeConstant, InitialValue, NumericLiteral, NumericType}

import scala.collection.mutable
import scala.jdk.OptionConverters.*

/**
 * Parses the DATA DIVISION:
 *
 * {{{
 * DATA DIVISION.
 * [WORKING-STORAGE SECTION. item...]
 *
 * item   = 01 | 77  data-name  clause... .
 * clause = PICTURE | PIC [IS] picture-string
 *        | VALUE [IS] literal | SPACE | SPACES | ZERO | ZEROS | ZEROES
 *        | [USAGE [IS]] DISPLAY
 * }}}
 *
 * The clauses can stand in any order, each at most once, and PICTURE must be there.
 */
private[frontend] final class DataDivision(tokens: Tokens):
  import DataDivision.*
  import tokens.*

  private val items = mutable.ArrayBuffer[DataItem]()
  private val names = mutable.HashSet[String]()
  private var size = 0L

  /** Reads the division, from the word DATA up to the first token that does not belong to it. */
  def parse(): List[DataItem] =
    advance()
    if !isWord("DIVISION") then unsupported(s"DATA followed by ${describe(token)}", token.line)
    advance()
    expectPeriod("DATA DIVISION header without a period")
    if isWord("WORKING-STORAGE") then
      advance()
      if !isWord("SECTION") then unsupported(s"WORKING-STORAGE followed by ${describe(token)}", token.line)
      advance()
      expectPeriod("WORKING-STORAGE SECTION header without a period")
      var more = true
      while more do
        token match
          case n: Token.Number => items += item(n)
          case _               => more = false
    token match
      case w: Token.Word if otherSections(w.upper) => unsupported(s"${w.upper} SECTION", w.line)
      case _                                       => items.toList

  private def item(level: Token.Number): DataItem =
    checkLevel(level)
    advance()
    val name = dataName()
    var picture: Option[DataType] = None
    var value: Option[(InitialValue, Int)] = None
    var usage = false
    while !token.isInstanceOf[Token.Period] do
      token match
        case w: Token.Word =>
          w.upper match
            case "PIC" | "PICTURE" =>
              if picture.nonEmpty then unsupported("second PICTURE clause", w.line)
              picture = Some(pictureClause())
            case "VALUE" =>
              if value.nonEmpty then unsupported("second VALUE clause", w.line)
              value = Some(valueClause())
            case "USAGE" | "DISPLAY" =>
              if usage then unsupported("second USAGE clause", w.line)
              usageClause()
              usage = true
            case upper => unsupported(otherClause(upper, w), w.line)
        case _: (Token.Number | Token.End) => unsupported("data description without a closing period", previousLine)
        case t                             => unsupported(s"${describe(t)} in a data description", t.line)
    advance()
    val dataType = picture.getOrElse(unsupported(s"item $name without a PICTURE clause (group item)", level.line))
    value.foreach((v, line) => checkValue(name, dataType, v, line))
    size += dataType.length
    if size > MaxSize then unsupported(TooLarge, level.line)
    DataItem(name, dataType, value.map(_._1).toJava, level.line)

  private def checkLevel(level: Token.Number): Unit =
    val n = level.value
    if n.sign != NumericLiteral.Sign.NONE || n.scale != 0 then
      unsupported("numeric literal where a level number is expected", level.line)
    if n.digits.length > 2 then unsupported(s"level number ${n.digits}", level.line)
    n.digits.toInt match
      case 1 | 77                 => ()
      case 66                     => unsupported("level 66 (RENAMES)", level.line)
      case 78                     => unsupported("level 78 (named constant)", level.line)
      case 88                     => unsupported("level 88 (condition name)", level.line)
      case l if l >= 2 && l <= 49 => unsupported(s"level ${n.digits} (item in a group)", level.line)
      case _                      => unsupported(s"level number ${n.digits}", level.line)

  /** Reads the name that must follow the level number, in capitals. */
  private def dataName(): String = token match
    case w: Token.Word if w.upper == "FILLER" => unsupported("FILLER item", w.line)
    case w: Token.Word if startsClause(w.upper) =>
      unsupported("item without a name", w.line)
    case w: Token.Word =>
      DataNames.problem(w).foreach(unsupported(_, w.line))
      if !names.add(w.upper) then unsupported(s"second item named ${w.upper}", w.line)
      advance()
      w.upper
    case p: Token.Period => unsupported("item without a name", p.line)
    case t               => unsupported(s"${describe(t)} as data name", t.line)

  private def skipIs(): Unit = if isWord("IS") then advance()

  private def pictureClause(): DataType =
    advance()
    skipIs()
    token match
      case p: Token.Picture =>
        val dataType = Pictures.dataType(p)
        advance()
        dataType
      case t => unsupported("PICTURE without a picture string", t.line)

  private def usageClause(): Unit =
    if isWord("USAGE") then
      advance()
      skipIs()
      if !isWord("DISPLAY") then unsupported(s"USAGE ${describe(token)}", token.line)
    advance()

  /** The value, and the line it stands on. */
  private def valueClause(): (InitialValue, Int) =
    advance()
    skipIs()
    val line = token.line
    val value = token match
      case l: Token.Literal => AlphanumericLiteral(l.value)
      case n: Token.Number  => n.value
      case w: Token.Word =>
        Vocabulary.supportedFigurative(w.upper).getOrElse:
          if w.upper == "ALL" then unsupported("ALL literal in VALUE", line)
          if Vocabulary.figurativeConstants(w.upper) then
            unsupported(s"figurative constant ${w.upper} in VALUE", line)
          unsupported(s"VALUE followed by ${w.upper}", line)
      case t => unsupported(s"VALUE followed by ${describe(t)}", line)
    advance()
    (value, line)

  /** Rejects the values that GnuCOBOL does not compile for an item of this type, or that break it. */
  private def checkValue(name: String, dataType: DataType, value: InitialValue, line: Int): Unit =
    (dataType, value) match
      case (_: NumericType, FigurativeConstant.SPACE) =>
        unsupported(s"VALUE SPACE for numeric item $name", line)
      case (t: NumericType, n: NumericLiteral) if !t.signed && n.sign != NumericLiteral.Sign.NONE =>
        unsupported(s"VALUE with a sign for unsigned item $name", line)
      case (_: AlphanumericType, n: NumericLiteral) if n.scale > 0 =>
        unsupported(s"VALUE with a decimal point for alphanumeric item $name", line)
      case (_, text: AlphanumericLiteral) if overrunsItem(text.value, dataType.length) =>
        unsupported(s"VALUE of one repeated character that is longer than item $name", line)
      case _ => ()

  private def otherClause(upper: String, word: Token.Word): String =
    if Vocabulary.divisions(upper) then "data description without a closing period"
    else if upper == "IS" then s"IS ${describe(peek())} in a data description"
    else if isOtherUsage(upper) then s"USAGE $upper"
    else if DataNames.isReserved(upper) then s"$upper clause"
    else s"unknown word ${word.text} in a data description"

private[frontend] object DataDivision:
  /**
   * How many bytes WORKING-STORAGE can take. GnuCOBOL goes further, but the items live in memory, so
   * there has to be a limit, and one that is reported beats running out of memory.
   */
  val MaxSize: Int = 16 * 1024 * 1024

  val TooLarge: String = s"WORKING-STORAGE larger than $MaxSize bytes"

  private val otherSections: Set[String] =
    Set("FILE", "LOCAL-STORAGE", "LINKAGE", "SCREEN", "REPORT", "COMMUNICATION")

  /**
   * Whether GnuCOBOL writes past the end of the item. It does so for a text of one repeated character,
   * and what it overwrites there decides how the program goes on. So there is no output to match.
   */
  private def overrunsItem(text: String, length: Int): Boolean =
    text.length > length && text.forall(_ == text.head)

  /** Words that start a clause, so that an item they follow directly has no name. */
  private val startsClause: Set[String] =
    Set("PIC", "PICTURE", "VALUE", "USAGE", "DISPLAY", "OCCURS", "REDEFINES", "SIGN", "BLANK", "JUST", "JUSTIFIED")

  /** Whether a word gives a usage other than DISPLAY. It does so with or without USAGE in front. */
  private def isOtherUsage(upper: String): Boolean =
    Set("BINARY", "PACKED-DECIMAL", "POINTER", "INDEX", "NATIONAL", "COMP")(upper) ||
      upper.startsWith("COMP-") || upper.startsWith("COMPUTATIONAL")
