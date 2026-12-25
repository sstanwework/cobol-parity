package cobolparity.frontend

import cobolparity.ir.*
import cobolparity.ir.RelationalOperator.*

import scala.jdk.CollectionConverters.*
import scala.jdk.OptionConverters.*

/**
 * Puts two sides of a comparison together.
 *
 * GnuCOBOL's compiler has looked at the sizes of both sides before the program runs. What it settles there, and
 * what it turns a literal into, is worked out here in the same way.
 */
private[frontend] final class Comparisons(items: Items):
  import Comparisons.*

  def relation(left: Value, operator: RelationalOperator, right: Value): Condition =
    if isLiteral(left) && isLiteral(right) then unsupported("comparison of two literals", right.line)
    else if isCalculated(left) || isCalculated(right) then
      Relation(calculable(left), operator, calculable(right))
    else
      (left.what, right.what) match
        case (item: DataReference, other: DataReference) => Relation(item, operator, other)
        case (item: DataReference, _) => withLiteral(item, operator, right, behind = true, Settling(left, right))
        case (_, item: DataReference) => withLiteral(item, operator, left, behind = false, Settling(right, left))
        case (a, b) => throw IllegalStateException(s"no item in $a and $b")

  /** What a condition name asks: whether its item has one of the values, or one between two of them. */
  def named(name: ConditionName, item: DataReference, line: Int): Condition =
    def compared(operator: RelationalOperator, value: LiteralValue) =
      relation(Value(item, line), operator, Value(value, line))
    val conditions = name.values.map:
      case ValueRange(value, None) => compared(EQUAL, value)
      case ValueRange(low, Some(high)) =>
        AllOf(List(compared(GREATER_OR_EQUAL, low), compared(LESS_OR_EQUAL, high)).asJava)
    if conditions.size == 1 then conditions.head else AnyOf(conditions.asJava)

  /** A class condition. GnuCOBOL accepts some more, but the program it makes of them can crash. */
  def classCondition(value: Value, characters: CharacterClass): Condition = value.what match
    case item: DataReference if !value.inParentheses => ClassCondition(item, characters)
    case _: DataReference => unsupported("class condition for an item in parentheses", value.line)
    case _ if isCalculated(value) => unsupported("class condition for an expression", value.line)
    case _                        => unsupported("class condition for a literal", value.line)

  /** A sign condition, which is a comparison with zero. */
  def signCondition(value: Value, operator: RelationalOperator): Condition =
    if isLiteral(value) then unsupported("sign condition for a literal", value.line)
    relation(value, operator, Value(FigurativeConstant.ZERO, value.line))

  /** The number that a value stands for in an expression. `place` says where, in case it is none. */
  def number(value: Value, place: String): Expression = value.what match
    case item: DataReference if item.part.isPresent =>
      unsupported(s"reference modification of ${item.name} $place", value.line)
    case item: DataReference =>
      items(item).`type` match
        case _: NumericType      => item
        case _: AlphanumericType => unsupported(s"alphanumeric item ${item.name} $place", value.line)
        case _: GroupType        => unsupported(s"group item ${item.name} $place", value.line)
    case other: Expression      => other
    case _: AlphanumericLiteral => unsupported(s"alphanumeric literal $place", value.line)
    case c: FigurativeConstant  => unsupported(s"figurative constant $c $place", value.line)

  /** One side when the other is an expression, or this one is. Then GnuCOBOL calculates both. */
  private def calculable(side: Value): Expression =
    val expression = side.what match
      case FigurativeConstant.ZERO => Zero
      case _                       => number(side, "compared with an expression")
    if Formula.registers(expression) > MaxRegisters then
      val construct = s"expression in a condition that needs more than $MaxRegisters intermediate results at once"
      unsupported(construct, side.line)
    expression

  private def withLiteral(
      item: DataReference,
      operator: RelationalOperator,
      literal: Value,
      behind: Boolean,
      settling: Settling,
  ): Condition =
    def compared(literal: Comparand) =
      if behind then Relation(item, operator, literal) else Relation(literal, operator, item)
    val unknownLength = items.fixedLength(item).isEmpty
    (items.typeOf(item), literal.what) match
      case (_, text: AlphanumericLiteral) if settling.texts && isSettledAsTooLong(item, operator, text) =>
        val construct = s"alphanumeric literal longer than the rest of ${item.name} compared for equality " +
          "with a part whose length is an item"
        unsupported(construct, literal.line)
      case (t: NumericType, n: NumericLiteral) =>
        val result = if settling.numbers then settled(t, n, operator, behind) else None
        result.map(Constant(_)).getOrElse:
          if behind && isSmallestLong(n) then unsupported(s"item compared with -$LargestLongPlusOne", literal.line)
          compared(n)
      case (t: NumericType, text: AlphanumericLiteral)
          if settling.texts && text.value.forall(c => c >= '0' && c <= '9') =>
        // It is compared as text, but first its length counts as that of a number.
        val number = NumericLiteral(NumericLiteral.Sign.NONE, text.value, 0)
        settled(t, number, operator, behind).map(Constant(_)).getOrElse(compared(text))
      case (_: NumericType, FigurativeConstant.ZERO) => compared(Zero)
      // GnuCOBOL's compiler reads such a literal in another way if it does not know the length of the item.
      case (_, _: NumericLiteral) if unknownLength =>
        unsupported(s"numeric literal compared with a part of ${item.name} whose length is an item", literal.line)
      case (_, FigurativeConstant.ZERO) if unknownLength => compared(FigurativeConstant.ZERO)
      case (t: (AlphanumericType | GroupType), n: NumericLiteral) =>
        compared(AlphanumericLiteral(asText(n, t.length, behind)))
      case (t: (AlphanumericType | GroupType), FigurativeConstant.ZERO) => compared(AlphanumericLiteral("0" * t.length))
      case (_, FigurativeConstant.SPACE)                  => compared(AlphanumericLiteral(" "))
      case (_, other: Comparand)                          => compared(other)

  /**
   * Whether GnuCOBOL's compiler settles `=` or `NOT =` of a part with a text. It takes a part whose start is a literal
   * and whose length is an item to end with its item at the latest. A text longer than that, without its spaces at
   * the end, is then never equal to the part, also when the part reaches behind its item and holds the text.
   */
  private def isSettledAsTooLong(item: DataReference, operator: RelationalOperator, text: AlphanumericLiteral) =
    val equality = operator == EQUAL || operator == NOT_EQUAL
    equality && (item.part.toScala.map(part => (part.start, part.length.toScala)) match
      case Some((start: Index.Literal, Some(_: (Index.Item | Index.Sum)))) =>
        text.value.reverse.dropWhile(_ == ' ').length > items(item).`type`.length - start.value + 1
      case _ => false)

private[frontend] object Comparisons:
  /**
   * How many numbers GnuCOBOL can hold at the same time while it works out one side. That is one fewer than in
   * COMPUTE.
   */
  private val MaxRegisters = 30

  private val Zero = NumericLiteral(NumericLiteral.Sign.NONE, "0", 0)

  private val LargestLongPlusOne = "9223372036854775808"

  /**
   * Whether it is the smallest number of 64 bits. GnuCOBOL writes that into its C code in a way the C compiler warns
   * about, because a C number has no sign of its own, and this one without its sign is too large.
   */
  private def isSmallestLong(literal: NumericLiteral): Boolean =
    literal.sign == NumericLiteral.Sign.MINUS && literal.scale == 0 &&
      literal.digits.dropWhile(_ == '0') == LargestLongPlusOne

  /**
   * Whether GnuCOBOL's compiler looks at the number of digits. It does not see the item behind parentheses, and not
   * the length of a text either, but it finds a number in there.
   */
  private final case class Settling(numbers: Boolean, texts: Boolean)

  private object Settling:
    def apply(item: Value, literal: Value): Settling =
      Settling(!item.inParentheses, !item.inParentheses && !literal.inParentheses)

  private def isLiteral(value: Value): Boolean = value.what match
    case _: (NumericLiteral | AlphanumericLiteral | FigurativeConstant) => true
    case _                                                              => false

  private def isCalculated(value: Value): Boolean = value.what match
    case _: (Operation | Negation) => true
    case _                         => false

  /**
   * The result of a comparison that GnuCOBOL's compiler does not leave to the program, because the literal has too
   * many digits for the item. Digits in front of the decimal point decide every comparison, and the sign does not
   * matter: -1000 counts as more than a PIC S9(3) can hold. Decimal places decide only whether the two are equal.
   */
  private def settled(
      item: NumericType,
      literal: NumericLiteral,
      operator: RelationalOperator,
      behind: Boolean,
  ): Option[Boolean] =
    // The result of an operation on two literals can have fewer digits than decimal places.
    val digits = "0" * (literal.scale - literal.digits.length) + literal.digits
    val (whole, fraction) = digits.splitAt(digits.length - literal.scale)
    if whole.dropWhile(_ == '0').length > item.digits - item.scale then
      operator match
        case EQUAL                      => Some(false)
        case NOT_EQUAL                  => Some(true)
        case LESS | LESS_OR_EQUAL       => Some(behind)
        case GREATER | GREATER_OR_EQUAL => Some(!behind)
    else if fraction.reverse.dropWhile(_ == '0').length > item.scale then
      operator match
        case EQUAL     => Some(false)
        case NOT_EQUAL => Some(true)
        case _         => None
    else None

  /**
   * The text that a numeric literal counts as beside an alphanumeric item: its digits without the decimal point,
   * behind its sign if it has one. If it has as many digits as the item has characters, the sign pushes the last
   * digit out. For a single digit behind the item the sign is dropped instead.
   */
  private def asText(literal: NumericLiteral, length: Int, behind: Boolean): String =
    val sign = literal.sign match
      case NumericLiteral.Sign.NONE  => ""
      case NumericLiteral.Sign.PLUS  => "+"
      case NumericLiteral.Sign.MINUS => "-"
    if literal.digits.length != length then sign + literal.digits
    else if length == 1 && behind then literal.digits
    else (sign + literal.digits).take(length)
