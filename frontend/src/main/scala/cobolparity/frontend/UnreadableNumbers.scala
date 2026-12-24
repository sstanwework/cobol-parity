package cobolparity.frontend

import cobolparity.ir.*

import scala.collection.mutable
import scala.jdk.CollectionConverters.*
import scala.jdk.OptionConverters.*

/**
 * Finds calculations and comparisons with a number that GnuCOBOL may be unable to read.
 *
 * Text can get into a numeric item. In an item of up to 19 digits every byte counts as something, whatever it
 * is. For a longer one GnuCOBOL calls a library that refuses some bytes, and then goes on with the number that
 * an earlier calculation left behind. There is no result to match in that case.
 *
 * The order of the statements is not looked at. An item counts as unreadable if any statement, or its VALUE, can
 * put such a byte into it.
 */
private[frontend] final class UnreadableNumbers(items: List[DataItem], statements: List[Statement]):
  import UnreadableNumbers.*

  private val all = withNested(statements)

  private val numbers: Map[String, NumericType] = items.flatMap { item =>
    item.`type` match
      case n: NumericType => Some(item.name -> n)
      case _              => None
  }.toMap

  /** Rejects the first statement that reads the number in an item of 20 or more digits with such a byte in it. */
  def reject(): Unit =
    if numbers.values.exists(_.digits > MaxReadableDigits) then
      val suspects = itemsWithRefusedBytes().filter(numbers(_).digits > MaxReadableDigits)
      for statement <- all do
        for name <- calculatesWith(statement).find(suspects) do
          unsupported(s"calculation with item $name of 20 or more digits, which can hold text", statement.line)
        for name <- comparesWith(statement).find(suspects) do
          unsupported(s"comparison with item $name of 20 or more digits, which can hold text", statement.line)

  /** The items whose number a statement reads for its conditions. */
  private def comparesWith(statement: Statement): List[String] = statement match
    case c: Choice        => c.branches.asScala.toList.flatMap(branch => comparedIn(branch.condition))
    case p: Perform       => conditionsOf(p.loop).flatMap(comparedIn)
    case p: InlinePerform => conditionsOf(p.loop).flatMap(comparedIn)
    case _                => Nil

  private def comparedIn(condition: Condition): List[String] = condition match
    case r: Relation                    => comparedIn(r.left, r.right)
    case n: Not                         => comparedIn(n.condition)
    case a: AllOf                       => a.conditions.asScala.toList.flatMap(comparedIn)
    case a: AnyOf                       => a.conditions.asScala.toList.flatMap(comparedIn)
    case _: (ClassCondition | Constant) => Nil

  private def comparedIn(left: Comparand, right: Comparand): List[String] = (left, right) match
    case (a: DataReference, b: DataReference) if comparesBytes(a, b) => Nil
    case (a: Expression, b: Expression)                              => itemsIn(a) ++ itemsIn(b)
    case _                                                           => Nil

  /** Whether GnuCOBOL compares two items without reading a number: one is a text, or both look the same. */
  private def comparesBytes(left: DataReference, right: DataReference): Boolean =
    (numbers.get(left.name), numbers.get(right.name)) match
      case (Some(a), Some(b)) => !a.signed && a == b
      case _                  => true

  /** The numeric items that can get a byte GnuCOBOL refuses, from a literal or from each other. */
  private def itemsWithRefusedBytes(): mutable.Set[String] =
    val found = mutable.HashSet[String]()
    for item <- items; number <- numbers.get(item.name) do
      item.value.toScala match
        case Some(text: AlphanumericLiteral) if hasRefusedByte(text.value.take(number.digits)) => found += item.name
        case _                                                                                 => ()
    val moves = all.collect { case m: Move => m }
    for move <- moves; receiver <- move.receivers.asScala; number <- numbers.get(receiver.name) do
      move.sender match
        // Only a whole number gets the characters of a literal. With decimal places they are read as a number.
        case text: AlphanumericLiteral if number.scale == 0 && hasRefusedByte(text.value.takeRight(number.digits)) =>
          found += receiver.name
        case _ => ()
    var before = -1
    while found.size > before do
      before = found.size
      for move <- moves; receiver <- move.receivers.asScala if numbers.contains(receiver.name) do
        move.sender match
          case item: DataReference if found(item.name) => found += receiver.name
          case _                                       => ()
    found

private[frontend] object UnreadableNumbers:
  /** The longest number in which every byte counts. */
  private val MaxReadableDigits = 19

  /** Whether the lower half of some byte is more than 9. The sign of a number does not change that half. */
  private def hasRefusedByte(text: String): Boolean = text.exists(c => (c & 0x0f) > 9)

  /** These statements, each followed by those inside it. A VARYING has the MOVEs and ADDs of its items inside it. */
  private def withNested(statements: List[Statement]): List[Statement] = statements.flatMap {
    case a: ArithmeticStatement =>
      a :: withNested(a.phrases.onSizeError.asScala.toList ++ a.phrases.notOnSizeError.asScala)
    case c: Choice =>
      c :: withNested(c.branches.asScala.toList.flatMap(_.statements.asScala) ++ c.otherwise.asScala)
    case p: Perform       => p :: stepsOf(p.loop)
    case p: InlinePerform => p :: stepsOf(p.loop) ++ withNested(p.statements.asScala.toList)
    case other            => List(other)
  }

  private def stepsOf(loop: Loop): List[Statement] = loop match
    case v: Varying => v.levels.asScala.toList.flatMap(level => List(level.start, level.step))
    case _          => Nil

  private def conditionsOf(loop: Loop): List[Condition] = loop match
    case u: Until           => List(u.condition)
    case v: Varying         => v.levels.asScala.toList.map(_.until)
    case _: (Once | Times)  => Nil

  /** The items whose number a statement reads in order to calculate. */
  private def calculatesWith(statement: Statement): List[String] = statement match
    case u: Update                                         => itemsIn(u.operand) ++ u.receivers.asScala.map(_.item.name)
    case c: Compute                                        => itemsIn(c.expression)
    case d: DivideWithRemainder                            => itemsIn(d.dividend) ++ itemsIn(d.divisor)
    case _: (Display | Move | Initialize | Choice | ControlStatement | Continue | StopRun) => Nil

  /** The items of an expression from left to right. A long sum is as deep as it is long, so this does not recurse. */
  private def itemsIn(expression: Expression): List[String] =
    val names = mutable.ListBuffer[String]()
    val open = mutable.Stack(expression)
    while open.nonEmpty do
      open.pop() match
        case _: NumericLiteral   => ()
        case item: DataReference => names += item.name
        case n: Negation         => open.push(n.operand)
        case o: Operation =>
          open.push(o.right)
          open.push(o.left)
    names.toList
