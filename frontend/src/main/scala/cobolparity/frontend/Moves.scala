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
          for construct <- problem(sender, receiver) do unsupported(construct, w.line)
          checkOverlap(sender, receiver, w.line)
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
      moves ++= names.map((name, item, nameLine) => setting(name, item, value, nameLine, line))
      token match
        case w: Token.Word => !DataNames.isReserved(w.upper)
        case _             => false
    do ()
    moves.toList

  /** The names in front of TO, each with its item and its line. */
  private def conditionNames(): List[(ConditionName, DataReference, Int)] =
    val names = ArrayBuffer[(ConditionName, DataReference, Int)]()
    while !isWord("TO") || names.isEmpty do
      token match
        case w: Token.Word if !DataNames.isReserved(w.upper) =>
          items.named(w) match
            case Named.Condition(name, item) => names += ((name, item, w.line))
            case Named.Data(item)            => unsupported(s"SET of item ${item.name}", w.line)
        case t => unsupported(s"SET with ${describe(t)} where a condition name is expected", t.line)
    advance()
    names.toList

  private def truthValue(): Boolean =
    val value = isWord("TRUE")
    if !value && !isWord("FALSE") then
      unsupported(s"SET ... TO ${describe(token)} where TRUE or FALSE is expected", token.line)
    advance()
    value

  private def setting(name: ConditionName, item: DataReference, value: Boolean, nameLine: Int, line: Int): Move =
    val sender: LiteralValue =
      if value then name.values.head.low
      else name.falseValue.getOrElse(unsupported(s"SET of ${name.name} TO FALSE without a FALSE value", nameLine))
    for construct <- problem(sender, item) do
      unsupported(s"SET of ${name.name}, which is a $construct", nameLine)
    Move(sender, List(item).asJava, line)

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
  private def problem(sender: Sender, receiver: DataReference): Option[String] =
    val scale = sender match
      case n: NumericLiteral => n.scale
      case r: DataReference =>
        items.typeOf(r) match
          case n: NumericType                    => n.scale
          case _: (AlphanumericType | GroupType) => 0
      case _: (AlphanumericLiteral | FigurativeConstant) => 0
    items.typeOf(receiver) match
      case _: NumericType if sender == FigurativeConstant.SPACE =>
        Some(s"MOVE of SPACE to numeric item ${receiver.name}")
      case _: AlphanumericType if scale > 0 =>
        Some(s"MOVE of a number with decimal places to alphanumeric item ${receiver.name}")
      case _: GroupType if scale > 0 && sender.isInstanceOf[NumericLiteral] =>
        Some(s"MOVE of a literal with decimal places to group item ${receiver.name}")
      case _ => None

  /**
   * Rejects a MOVE between two items that share bytes, if one of them is a number and both places are known now.
   * GnuCOBOL's result depends on the order in which it clears and copies the bytes then. ADR-0008 says more.
   */
  private def checkOverlap(sender: Sender, receiver: DataReference, line: Int): Unit = sender match
    case from: DataReference =>
      for
        a <- items.fixedPlace(from)
        b <- items.fixedPlace(receiver)
        if a.overlaps(b) && !a.isSameAs(b) && (a.isNumber || b.isNumber)
      do unsupported(s"MOVE between ${from.name} and ${receiver.name}, which share bytes, one of them a number", line)
    case _ => ()
