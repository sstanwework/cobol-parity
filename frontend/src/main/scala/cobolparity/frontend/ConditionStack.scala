package cobolparity.frontend

import cobolparity.frontend.Token.describe
import cobolparity.ir.*

import scala.collection.mutable.ArrayBuffer
import scala.jdk.CollectionConverters.*

/**
 * A part of a condition that has been read.
 *
 * GnuCOBOL finds out only late whether a name or a pair of parentheses is something to compare or a condition of its
 * own. So both are on the same stack.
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

/**
 * Something that is true or false.
 *
 * @param isRelation   whether it is one comparison, as it is written or as a sign condition
 * @param isJoined     whether it is several conditions with AND or OR between them
 * @param startsWithZeroTest whether the first condition in it is an `A IS ZERO` without NOT
 */
private[frontend] final case class Truth(
    condition: Condition,
    line: Int,
    isRelation: Boolean = false,
    isJoined: Boolean = false,
    startsWithZeroTest: Boolean = false,
) extends Part

/**
 * The parts and operators of a condition, put together the way GnuCOBOL does it.
 *
 * Each operator has a rank. Before one goes onto the stack, the operators that bind more closely are carried out. A
 * comparison is remembered for what is left out later: the subject and the operator of `A = 5` belong to the 6 in
 * `A = 5 OR 6`. This is not a grammar, and it gives some conditions a meaning that nobody would expect. ADR-0006 has
 * examples.
 */
private[frontend] final class ConditionStack(comparisons: Comparisons, operands: Operands):
  import ConditionStack.*

  private val stack = ArrayBuffer[Part | Mark]()
  /** The left side of the last comparison, for a comparison without one. */
  private var subject: Option[Part] = None
  /** The operator of the last comparison. */
  private var operator: Option[RelationalOperator] = None
  private var depth = 0

  /** The entry `distance` places from the top, which is at distance 1. */
  private def at(distance: Int): Option[Part | Mark] = stack.lift(stack.length - distance)

  private def replace(count: Int, part: Part): Unit =
    stack.dropRightInPlace(count)
    stack += part

  /** A number, an item, a literal or a condition. `token` is where it starts. */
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

  /** A condition name. GnuCOBOL does not take one behind an operator, but takes it in parentheses. */
  def conditionName(name: ConditionName, item: DataReference, token: Token): Unit =
    (at(2), at(1)) match
      case (Some(_: Part), Some(_: Mark.Comparison)) =>
        unsupported(s"condition name ${name.name} where a value is expected", token.line)
      case _ => operand(Truth(comparisons.named(name, item, token.line), token.line), token)

  def calculate(operator: Operator): Unit = add(Mark.Calculation(operator))

  def compare(operator: RelationalOperator): Unit =
    if at(1).contains(Mark.Not) then stack(stack.length - 1) = Mark.Comparison(opposite(operator))
    else add(Mark.Comparison(operator))

  def not(): Unit = add(Mark.Not)

  /** Whether NOT is the last thing on the stack. */
  def endsWithNot: Boolean = at(1).contains(Mark.Not)

  private def add(mark: Mark): Unit =
    reduce(mark.rank)
    stack += mark

  def and(): Unit = join(Mark.And)

  def or(): Unit = join(Mark.Or)

  private def join(mark: Mark): Unit =
    reduce(mark.rank)
    (at(2), at(1)) match
      case (_, Some(value: Value)) if subject.isEmpty      => unsupported(NoCondition, value.line)
      case (Some(Mark.And | Mark.Or), Some(value: Value)) => replace(1, complete(value))
      case _                                              => ()
    stack += mark

  def open(line: Int): Unit =
    if at(1).exists(_.isInstanceOf[Part]) then
      unsupported("parenthesis behind an operand (subscript or reference modification)", line)
    if depth == MaxDepth then unsupported(s"parentheses nested more than $MaxDepth deep", line)
    depth += 1
    (at(2), at(1)) match
      case (Some(left: Part), Some(Mark.Comparison(o))) =>
        subject = Some(left)
        operator = Some(o)
      case (_, Some(Mark.Comparison(o))) => operator = Some(o)
      case _                             => ()
    stack += Mark.Open

  def close(line: Int): Unit =
    reduce(CloseRank)
    (at(2), at(1)) match
      case (Some(Mark.Open), Some(part: Part)) =>
        stack.dropRightInPlace(2)
        depth -= 1
        part match
          case truth: Truth =>
            // A comparison in parentheses is complete. What follows cannot borrow from it.
            if truth.isRelation then subject = None
            push(truth)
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
    test(line)(value => Truth(comparisons.signCondition(value, operator), value.line, isRelation = true))

  /** ZERO, which is a value behind an operator and a sign condition behind a value. */
  def zero(token: Token): Unit = at(1) match
    case Some(_: Part | Mark.Not) =>
      test(token.line) { value =>
        val isZero = comparisons.signCondition(value, RelationalOperator.EQUAL)
        Truth(isZero, value.line, isRelation = true, startsWithZeroTest = true)
      }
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
      case List(truth: Truth) if truth.isJoined && truth.startsWithZeroTest =>
        unsupported("test for ZERO in front of AND or OR", truth.line)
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
      val result = operands.operation(o, number(left), number(last), last.line)
      replace(3, Value(result, left.line))
      true
    case (Some(left: Part), Mark.Comparison(o)) =>
      subject = Some(left)
      operator = Some(o)
      replace(3, compared(left, o, last))
      true
    case (Some(Mark.And | Mark.Or), Mark.Comparison(o)) =>
      operator = Some(o)
      replace(2, related(subject, Some(o), last))
      true
    case (_, Mark.Not) =>
      replace(2, negate(complete(last)))
      true
    case (Some(left: Part), Mark.And | Mark.Or) =>
      val second = complete(last)
      val first = complete(left)
      val conditions = partsOf(first.condition, mark) ++ partsOf(second.condition, mark)
      val joined = if mark == Mark.And then AllOf(conditions.asJava) else AnyOf(conditions.asJava)
      replace(3, Truth(joined, first.line, isJoined = true, startsWithZeroTest = first.startsWithZeroTest))
      true
    case _ => false

  /** A comparison with both sides. If the right one is a condition already, GnuCOBOL forgets about the left one. */
  private def compared(left: Part, operator: RelationalOperator, right: Part): Truth = (left, right) match
    case (_: Value, condition: Truth) => condition
    case _                            => related(Some(left), Some(operator), right)

  /** The condition that a part stands for. A value gets what the last comparison had. */
  private def complete(part: Part): Truth = part match
    case truth: Truth => truth
    case value: Value => related(subject, operator, value)

  private def related(left: Option[Part], operator: Option[RelationalOperator], right: Part): Truth =
    (left, operator, right) match
      case (Some(l: Value), Some(o), r: Value) => Truth(comparisons.relation(l, o, r), r.line, isRelation = true)
      case (Some(l: Truth), _, _)              => unsupported("condition where a value is expected", l.line)
      case (_, _, r: Truth)                    => unsupported("condition where a value is expected", r.line)
      case _                                   => unsupported(NoCondition, right.line)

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
    case And extends Mark(5)
    case Or extends Mark(6)
    case Open extends Mark(8)

  private inline val ComparisonRank = 3
  /** The rank of a closing parenthesis, which never is on the stack. */
  private inline val CloseRank = 7
  private inline val EndRank = 7

  private def negate(truth: Truth): Truth = truth.condition match
    case not: Not => Truth(not.condition, truth.line)
    case other    => Truth(Not(other), truth.line)

  /** The conditions that `mark` joins in a condition, so that a long chain is one list. */
  private def partsOf(condition: Condition, mark: ConditionStack.Mark): List[Condition] = (condition, mark) match
    case (all: AllOf, Mark.And) => all.conditions.asScala.toList
    case (any: AnyOf, Mark.Or)  => any.conditions.asScala.toList
    case (other, _)             => List(other)

  private def opposite(operator: RelationalOperator): RelationalOperator = operator match
    case RelationalOperator.EQUAL            => RelationalOperator.NOT_EQUAL
    case RelationalOperator.NOT_EQUAL        => RelationalOperator.EQUAL
    case RelationalOperator.LESS             => RelationalOperator.GREATER_OR_EQUAL
    case RelationalOperator.LESS_OR_EQUAL    => RelationalOperator.GREATER
    case RelationalOperator.GREATER          => RelationalOperator.LESS_OR_EQUAL
    case RelationalOperator.GREATER_OR_EQUAL => RelationalOperator.LESS
