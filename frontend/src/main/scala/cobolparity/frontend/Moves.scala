package cobolparity.frontend

import cobolparity.frontend.Token.describe
import cobolparity.ir.*

import scala.collection.mutable.ArrayBuffer
import scala.jdk.CollectionConverters.*

/**
 * Parses the statements that copy one value:
 *
 * {{{
 * MOVE sender TO data-name...
 * SET {condition-name... TO {TRUE | FALSE}}...
 *
 * sender = literal | data-name | SPACE | SPACES | ZERO | ZEROS | ZEROES
 * }}}
 */
private[frontend] final class Moves(tokens: Tokens, items: Items):
  import tokens.*

  def move(): Move =
    val line = token.line
    advance()
    val sender = moveSender()
    if !isWord("TO") then unsupported(s"MOVE with ${describe(token)} where TO is expected", token.line)
    advance()
    val receivers = ArrayBuffer[DataReference]()
    var more = true
    while more do
      token match
        case w: Token.Word if !DataNames.isReserved(w.upper) =>
          val receiver = items.reference(w)
          for construct <- problem(sender, items(receiver)) do unsupported(construct, w.line)
          receivers += receiver
        case _ => more = false
    if receivers.isEmpty then unsupported(s"${describe(token)} as receiver of MOVE", token.line)
    Move(sender, receivers.asJava, line)

  /** Reads a SET. Setting a condition name moves its first value, or its FALSE value, to the item it belongs to. */
  def set(): List[Move] =
    val line = token.line
    advance()
    val moves = ArrayBuffer[Move]()
    while
      val names = conditionNames()
      val value = truthValue()
      moves ++= names.map((name, nameLine) => setting(name, value, nameLine, line))
      token match
        case w: Token.Word => !DataNames.isReserved(w.upper)
        case _             => false
    do ()
    moves.toList

  /** The names in front of TO, each with its line. */
  private def conditionNames(): List[(ConditionName, Int)] =
    val names = ArrayBuffer[(ConditionName, Int)]()
    while !isWord("TO") || names.isEmpty do
      token match
        case w: Token.Word if !DataNames.isReserved(w.upper) =>
          val name = items.conditionName(w).getOrElse:
            unsupported(s"SET of item ${items.reference(w).name}", w.line)
          names += name -> w.line
        case t => unsupported(s"SET with ${describe(t)} where a condition name is expected", t.line)
    advance()
    names.toList

  private def truthValue(): Boolean =
    val value = isWord("TRUE")
    if !value && !isWord("FALSE") then
      unsupported(s"SET ... TO ${describe(token)} where TRUE or FALSE is expected", token.line)
    advance()
    value

  private def setting(name: ConditionName, value: Boolean, nameLine: Int, line: Int): Move =
    val sender: LiteralValue =
      if value then name.values.head.low
      else name.falseValue.getOrElse(unsupported(s"SET of ${name.name} TO FALSE without a FALSE value", nameLine))
    for construct <- problem(sender, items(name.item)) do
      unsupported(s"SET of ${name.name}, which is a $construct", nameLine)
    Move(sender, List(name.item).asJava, line)

  private def moveSender(): Sender = token match
    case l: Token.Literal =>
      advance()
      AlphanumericLiteral(l.value)
    case n: Token.Number =>
      advance()
      n.value
    case w: Token.Word if Vocabulary.supportedFigurative(w.upper).nonEmpty =>
      advance()
      Vocabulary.supportedFigurative(w.upper).get
    case w: Token.Word if w.upper == "ALL" => unsupported("ALL literal in MOVE", w.line)
    case w: Token.Word if w.upper == "CORRESPONDING" || w.upper == "CORR" =>
      unsupported("MOVE CORRESPONDING", w.line)
    case w: Token.Word if Vocabulary.figurativeConstants(w.upper) =>
      unsupported(s"figurative constant ${w.upper} in MOVE", w.line)
    case w: Token.Word if !DataNames.isReserved(w.upper) => items.reference(w)
    case t                                               => unsupported(s"${describe(t)} as sender of MOVE", t.line)

  /** Names the construct if GnuCOBOL does not compile a MOVE of this kind. */
  private def problem(sender: Sender, receiver: DataItem): Option[String] =
    val scale = sender match
      case n: NumericLiteral => n.scale
      case r: DataReference =>
        items(r).`type` match
          case n: NumericType      => n.scale
          case _: (AlphanumericType | GroupType) => 0
      case _: (AlphanumericLiteral | FigurativeConstant) => 0
    receiver.`type` match
      case _: NumericType if sender == FigurativeConstant.SPACE =>
        Some(s"MOVE of SPACE to numeric item ${receiver.name}")
      case _: AlphanumericType if scale > 0 =>
        Some(s"MOVE of a number with decimal places to alphanumeric item ${receiver.name}")
      case _ => None
