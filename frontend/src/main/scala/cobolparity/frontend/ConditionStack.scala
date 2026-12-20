package cobolparity.frontend

import cobolparity.frontend.Operands.operation
import cobolparity.frontend.Token.describe
import cobolparity.ir.*

import scala.collection.mutable.ArrayBuffer

/**
 * A part of a condition that has been read.
 *
 * GnuCOBOL finds out only late whether a pair of parentheses is something to compare or a condition of its own. So
 * both are on the same stack.
 */
private[frontend] sealed trait Part:
  def line: Int

/**
 * Something to compare or to calculate with.
 *
 * @param inParentheses whether there are parentheses around the whole of it
 */
private[frontend] final case class Value(
    what: Comparand | FigurativeConstant,
    line: Int,
    inParentheses: Boolean = false,
) extends Part

/** Something that is true or false. */
private[frontend] final case class Truth(condition: Condition, line: Int) extends Part

/**
 * The parts and operators of a condition, put together the way GnuCOBOL does it.
 *
 * Each operator has a rank. Before one goes onto the stack, the operators that bind more closely are carried out.
 */
private[frontend] final class ConditionStack(comparisons: Comparisons):
  import ConditionStack.*

  private val stack = ArrayBuffer[Part | Mark]()
  private var depth = 0

  /** The entry `distance` places from the top, which is at distance 1. */
  private def at(distance: Int): Option[Part | Mark] = stack.lift(stack.length - distance)

  private def replace(count: Int, part: Part): Unit =
    stack.dropRightInPlace(count)
    stack += part

  /** A number, an item or a literal. `token` is where it starts. */
  def operand(part: Part, token: Token): Unit =
    if at(1).exists(_.isInstanceOf[Part]) then
      unsupported(s"${describe(token)} where an operator is expected", token.line)
    push(part)

  private def push(part: Part): Unit = (at(2), at(1)) match
    // A plus or minus with nothing in front is a sign.
    case (before, Some(Mark.Calculation(sign @ (Operator.ADD | Operator.SUBTRACT))))
        if !before.exists(_.isInstanceOf[Part]) =>
      replace(1, if sign == Operator.ADD then part else Value(Negation(number(part)), part.line))
    case _ => stack += part

  def calculate(operator: Operator): Unit = add(Mark.Calculation(operator))

  def compare(operator: RelationalOperator): Unit =
    if at(1).contains(Mark.Not) then stack(stack.length - 1) = Mark.Comparison(opposite(operator))
    else add(Mark.Comparison(operator))

  def not(line: Int): Unit =
    if !at(1).exists(_.isInstanceOf[Value]) then unsupported("NOT in front of a condition", line)
    stack += Mark.Not

  /** Whether NOT is the last thing on the stack. */
  def endsWithNot: Boolean = at(1).contains(Mark.Not)

  private def add(mark: Mark): Unit =
    reduce(mark.rank)
    stack += mark

  def open(line: Int): Unit =
    if at(1).exists(_.isInstanceOf[Part]) then
      unsupported("parenthesis behind an operand (subscript or reference modification)", line)
    if depth == MaxDepth then unsupported(s"parentheses nested more than $MaxDepth deep", line)
    depth += 1
    stack += Mark.Open

  def close(line: Int): Unit =
    reduce(CloseRank)
    (at(2), at(1)) match
      case (Some(Mark.Open), Some(part: Part)) =>
        stack.dropRightInPlace(2)
        depth -= 1
        part match
          case truth: Truth => push(truth)
          case value: Value =>
            if value.what == FigurativeConstant.ZERO && endsWithNot then
              unsupported("ZERO in parentheses behind NOT", value.line)
            push(value.copy(inParentheses = true))
      case _ => unsupported("parenthesis where an operand is expected", line)

  /** A class condition for the value in front. */
  def classCondition(characters: CharacterClass, line: Int): Unit =
    test(line)(value => Truth(comparisons.classCondition(value, characters), value.line))

  /** A sign condition for the value in front. */
  def signCondition(operator: RelationalOperator, line: Int): Unit =
    test(line)(value => Truth(comparisons.signCondition(value, operator), value.line))

  /** ZERO, which is a value behind an operator and a sign condition behind a value. */
  def zero(token: Token): Unit = at(1) match
    case Some(_: Part | Mark.Not) =>
      signCondition(RelationalOperator.EQUAL, token.line)
    case _ => operand(Value(FigurativeConstant.ZERO, token.line), token)

  private def test(line: Int)(condition: Value => Truth): Unit =
    val negated = endsWithNot
    if negated then stack.dropRightInPlace(1)
    reduce(ComparisonRank)
    at(1) match
      case Some(value: Value) => replace(1, if negated then negate(condition(value)) else condition(value))
      case _                  => unsupported("class or sign condition without an operand in front", line)

  /** What the whole condition is, once `next` is a token that does not belong to it. */
  def finish(next: Token): Part =
    reduce(EndRank)
    stack.toList match
      case List(part: Part) => part
      case _ =>
        at(1) match
          case Some(_: Part) if stack.contains(Mark.Open) =>
            unsupported(s"${describe(next)} where ) is expected", next.line)
          case Some(part: Part) => unsupported("condition that is not complete", part.line)
          case _                => unsupported(s"${describe(next)} where an operand is expected", next.line)

  /** Carries out the operators on the stack, from the last one back to the first with a higher rank than `rank`. */
  private def reduce(rank: Int): Unit =
    var more = true
    while more do
      more = (at(3), at(2), at(1)) match
        case (before, Some(mark: Mark), Some(last: Part)) if mark.rank <= rank => carryOut(before, mark, last)
        case _                                                               => false

  /** Returns whether the operator had what it needs. */
  private def carryOut(before: Option[Part | Mark], mark: Mark, last: Part): Boolean = (before, mark) match
    case (Some(left: Part), Mark.Calculation(o)) =>
      val result = operation(o, number(left), number(last), last.line)
      replace(3, Value(result, left.line))
      true
    case (Some(left: Part), Mark.Comparison(o)) =>
      replace(3, compared(left, o, last))
      true
    case _ => false

  private def compared(left: Part, operator: RelationalOperator, right: Part): Truth = (left, right) match
    case (l: Value, r: Value) => Truth(comparisons.relation(l, operator, r), r.line)
    case (l: Truth, _)        => unsupported("condition where a value is expected", l.line)
    case (_, r: Truth)        => unsupported("condition where a value is expected", r.line)

  private def number(part: Part): Expression = part match
    case value: Value => comparisons.number(value, "in an expression")
    case _: Truth     => unsupported("condition in an expression", part.line)

private[frontend] object ConditionStack:
  val NoCondition = "value where a condition is expected"

  /** How deep parentheses can be nested. GnuCOBOL goes further than that. */
  private val MaxDepth = 100

  /** Everything on the stack that is not a part. Operators with a lower rank are carried out first. */
  private enum Mark(val rank: Int):
    case Calculation(operator: Operator)
        extends Mark(if operator == Operator.MULTIPLY || operator == Operator.DIVIDE then 1 else 2)
    case Comparison(operator: RelationalOperator) extends Mark(ComparisonRank)
    case Not extends Mark(4)
    case Open extends Mark(6)

  private inline val ComparisonRank = 3
  /** The rank of a closing parenthesis, which never is on the stack. */
  private inline val CloseRank = 5
  private inline val EndRank = 5

  private def negate(truth: Truth): Truth = Truth(Not(truth.condition), truth.line)

  private def opposite(operator: RelationalOperator): RelationalOperator = operator match
    case RelationalOperator.EQUAL            => RelationalOperator.NOT_EQUAL
    case RelationalOperator.NOT_EQUAL        => RelationalOperator.EQUAL
    case RelationalOperator.LESS             => RelationalOperator.GREATER_OR_EQUAL
    case RelationalOperator.LESS_OR_EQUAL    => RelationalOperator.GREATER
    case RelationalOperator.GREATER          => RelationalOperator.LESS_OR_EQUAL
    case RelationalOperator.GREATER_OR_EQUAL => RelationalOperator.LESS
