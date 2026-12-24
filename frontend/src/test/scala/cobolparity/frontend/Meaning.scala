package cobolparity.frontend

import cobolparity.ir.*

import scala.jdk.CollectionConverters.*

/** Writes conditions as text, with every side and operator in its place, so that tests can list what they mean. */
object Meaning:
  /** The condition of the IF that a program starts with. */
  def ofFirstIf(source: Array[Byte]): String = Frontend.compile(source).statements.get(0) match
    case c: Choice => of(c.branches.get(0).condition)
    case other     => s"no IF: $other"

  def of(condition: Condition): String = condition match
    case r: Relation       => s"${side(r.left)} ${operator(r.operator)} ${side(r.right)}"
    case c: ClassCondition => s"${c.item.name} ${c.characters.toString.replace('_', '-')}"
    case n: Not            => s"NOT ${inner(n.condition)}"
    case a: AllOf          => a.conditions.asScala.map(inner).mkString(" AND ")
    case a: AnyOf          => a.conditions.asScala.map(inner).mkString(" OR ")
    case c: Constant       => c.value.toString.toUpperCase

  private def inner(condition: Condition): String = condition match
    case _: (AllOf | AnyOf) => s"(${of(condition)})"
    case _                  => of(condition)

  private def side(comparand: Comparand): String = comparand match
    case text: AlphanumericLiteral => s"'${text.value}'"
    case e: Expression             => expression(e)
    case f: FigurativeConstant     => f.toString

  def expression(e: Expression): String = e match
    case n: NumericLiteral   => number(n)
    case item: DataReference => item.name
    case n: Negation         => s"-(${expression(n.operand)})"
    case o: Operation        => s"(${expression(o.left)} ${calculation(o.operator)} ${expression(o.right)})"

  private def number(n: NumericLiteral): String =
    val sign = n.sign match
      case NumericLiteral.Sign.NONE  => ""
      case NumericLiteral.Sign.PLUS  => "+"
      case NumericLiteral.Sign.MINUS => "-"
    if n.scale == 0 then sign + n.digits
    else
      val (whole, fraction) = n.digits.reverse.padTo(n.scale, '0').reverse.splitAt(n.digits.length.max(n.scale) - n.scale)
      s"$sign$whole.$fraction"

  private def calculation(o: Operator): String = o match
    case Operator.ADD      => "+"
    case Operator.SUBTRACT => "-"
    case Operator.MULTIPLY => "*"
    case Operator.DIVIDE   => "/"

  private def operator(o: RelationalOperator): String = o match
    case RelationalOperator.EQUAL            => "="
    case RelationalOperator.NOT_EQUAL        => "<>"
    case RelationalOperator.LESS             => "<"
    case RelationalOperator.LESS_OR_EQUAL    => "<="
    case RelationalOperator.GREATER          => ">"
    case RelationalOperator.GREATER_OR_EQUAL => ">="
