package cobolparity.frontend

import cobolparity.frontend.Token.describe
import cobolparity.ir.{
  AllOf, AnyOf, Branch, Choice, Condition, Constant, Continue, GoToDepending, Not, RelationalOperator, Statement,
}

import scala.collection.mutable.ArrayBuffer
import scala.jdk.CollectionConverters.*

/**
 * Parses the statements that decide what runs next:
 *
 * {{{
 * IF condition [THEN] statement... [ELSE statement...] [END-IF]
 *
 * EVALUATE subject [ALSO subject]...
 *   {{WHEN object [ALSO object]...}... statement...}...
 *   [WHEN OTHER statement...]
 * [END-EVALUATE]
 *
 * subject = side | condition | TRUE | FALSE
 * object  = ANY
 *         | [NOT] side [{THRU | THROUGH} side]     for a subject that is a side of a comparison
 *         | condition | TRUE | FALSE               for TRUE and FALSE as the subject
 *         | TRUE | FALSE                           for a condition as the subject
 * }}}
 *
 * An ELSE belongs to the last IF that has none yet, and a WHEN to the last EVALUATE that can still have one. Without
 * END-IF or END-EVALUATE, the statement ends where no other statement follows.
 *
 * @param statements reads the statements of a branch
 */
private[frontend] final class Decisions(
    tokens: Tokens,
    items: Items,
    operands: Operands,
    statements: Body => List[Statement],
):
  import Decisions.*
  import tokens.*

  private val conditions = Conditions(tokens, items, operands)
  private val comparisons = Comparisons(items)
  /** How many EVALUATE statements the current token is in. */
  private var evaluates = 0

  def ifStatement(): Choice =
    val line = token.line
    val condition = conditions.condition()
    if isWord("THEN") then advance()
    val branch = Branch(condition, statements(Body.If).asJava)
    val otherwise =
      if isWord("ELSE") then
        advance()
        statements(Body.Else)
      else Nil
    if isWord("END-IF") then advance()
    Choice(List(branch).asJava, otherwise.asJava, line)

  /** Each group of WHENs becomes a branch. Its condition compares the subjects with the objects. */
  def evaluate(): Choice =
    val line = token.line
    if evaluates == MaxEvaluates then unsupported(s"EVALUATE nested more than $MaxEvaluates deep", line)
    evaluates += 1
    val subjects = ArrayBuffer(subject())
    while isWord("ALSO") do
      if subjects.size == MaxSubjects then unsupported(s"EVALUATE with more than $MaxSubjects subjects", token.line)
      subjects += subject()
    if !isWord("WHEN") then unsupported(s"EVALUATE with ${describe(token)} where WHEN is expected", token.line)
    val branches = ArrayBuffer[Branch]()
    var otherwise = Option.empty[List[Statement]]
    while isWord("WHEN") && otherwise.isEmpty do
      whens(subjects.toList, isFirst = branches.isEmpty) match
        case Some(condition) =>
          val body = statements(Body.When)
          branches += Branch(condition, body.asJava, goesOn(body.last))
        case None => otherwise = Some(statements(Body.WhenOther))
    if isWord("END-EVALUATE") then advance()
    evaluates -= 1
    Choice(branches.asJava, otherwise.getOrElse(Nil).asJava, line)

  /**
   * Whether the next WHEN is tested behind the one whose last statement has just been read. GnuCOBOL writes no jump to
   * the end of the EVALUATE behind a GO TO or an EXIT, although these two do not always leave it.
   */
  private def goesOn(last: Statement): Boolean = last match
    case _: GoToDepending => true
    case _: Continue      => previousIsWord("EXIT")
    case _                => false

  /** Moves past EVALUATE or ALSO and reads the subject behind it. */
  private def subject(): Subject = inFormula {
    advance()
    truthValue().map(Subject.Is(_)).getOrElse(Subject.Of(part()))
  }

  /** Reads a side of a comparison or a condition. Here, GnuCOBOL forgets about parentheses around a value. */
  private def part(): Part = conditions.part() match
    case value: Value => value.copy(inParentheses = false)
    case truth: Truth => truth

  /** Reads the WHENs in front of the next statement. Returns their condition, or nothing for WHEN OTHER. */
  private def whens(subjects: List[Subject], isFirst: Boolean): Option[Condition] =
    val alternatives = ArrayBuffer[Condition]()
    var isOther = false
    while isWord("WHEN") && !isOther do
      val line = token.line
      val parts = ArrayBuffer[Condition]()
      for (subject, number) <- subjects.zipWithIndex if !isOther do
        if number > 0 && !isWord("ALSO") then
          unsupported(s"WHEN with $number objects for ${subjects.size} subjects of EVALUATE", line)
        isOther = inFormula {
          advance()
          val other = number == 0 && isWord("OTHER")
          if other then advance() else parts += matches(subject)
          other
        }
      if isOther && (isFirst || alternatives.nonEmpty) then
        unsupported("WHEN OTHER without statements for a WHEN in front", line)
      if isWord("ALSO") then
        unsupported(s"WHEN with more objects than the ${subjects.size} subjects of EVALUATE", token.line)
      if !isOther then alternatives += (if parts.size == 1 then parts.head else AllOf(parts.asJava))
    if isOther then None
    else Some(if alternatives.size == 1 then alternatives.head else AnyOf(alternatives.asJava))

  /** Reads one object, and returns the condition under which it matches the subject. */
  private def matches(subject: Subject): Condition =
    if isWord("ANY") then
      advance()
      Constant(true)
    else
      subject match
        case Subject.Of(value: Value) => matchesValue(value)
        case Subject.Of(truth: Truth) =>
          val line = token.line
          val wanted = truthValue().getOrElse(unsupported("object other than TRUE, FALSE or ANY for a condition", line))
          if wanted then truth.condition else Not(truth.condition)
        case Subject.Is(wanted) =>
          truthValue() match
            case Some(value) => Constant(value == wanted)
            case None =>
              val condition = conditions.whole()
              if isWord("THRU") || isWord("THROUGH") then unsupported("range of conditions", token.line)
              if wanted then condition else Not(condition)

  /** A value, or a range of them, for a subject that is a value too. */
  private def matchesValue(subject: Value): Condition =
    val negated = isWord("NOT")
    if negated then advance()
    val low = valueObject()
    if !isWord("THRU") && !isWord("THROUGH") then
      comparisons.relation(subject, if negated then RelationalOperator.NOT_EQUAL else RelationalOperator.EQUAL, low)
    else
      advance()
      val high = valueObject()
      // GnuCOBOL has the lower end in front, and it reads the two sides of a comparison in different ways.
      val range = AllOf(
        List(
          comparisons.relation(low, RelationalOperator.LESS_OR_EQUAL, subject),
          comparisons.relation(subject, RelationalOperator.LESS_OR_EQUAL, high),
        ).asJava
      )
      if negated then Not(range) else range

  private def valueObject(): Value =
    for value <- truthValue() do unsupported(s"object ${value.toString.toUpperCase} for a value", previousLine)
    part() match
      case value: Value => value
      case truth: Truth => unsupported("condition as an object for a value", truth.line)

  /** Reads TRUE or FALSE, if one of them comes next. */
  private def truthValue(): Option[Boolean] =
    val value = isWord("TRUE")
    if !value && !isWord("FALSE") then None
    else
      advance()
      Some(value)

private[frontend] object Decisions:
  /** GnuCOBOL's limits. */
  private val MaxEvaluates = 31
  private val MaxSubjects = 31

  /** What stands behind EVALUATE or ALSO. */
  private enum Subject:
    case Is(value: Boolean)
    case Of(part: Part)
