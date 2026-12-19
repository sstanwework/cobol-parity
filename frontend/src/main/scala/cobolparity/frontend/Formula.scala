package cobolparity.frontend

import cobolparity.frontend.Operands.operation
import cobolparity.frontend.Token.describe
import cobolparity.ir.*

/**
 * Parses the right side of COMPUTE:
 *
 * {{{
 * expression = term [{+ | -} term]...
 * term       = factor [{* | /} factor]...
 * factor     = [+ | -] primary
 * primary    = numeric-literal | numeric-item | ( expression )
 * }}}
 *
 * Operations with the same rank are carried out from left to right. A sign in front counts for the factor alone,
 * and a plus there does nothing.
 */
private[frontend] final class Formula(tokens: Tokens, operands: Operands):
  import Formula.*
  import tokens.*

  def parse(): Expression =
    val line = token.line
    val result = expression(0)
    token match
      case t: (Token.Symbol | Token.Number | Token.Literal) =>
        unsupported(s"${describe(t)} where an operator is expected", t.line)
      case _ => ()
    if registers(result) > MaxRegisters then
      unsupported(s"expression that needs more than $MaxRegisters intermediate results at once", line)
    result

  /** `depth` is the number of parentheses around the expression. */
  private def expression(depth: Int): Expression =
    var result = term(depth)
    while isSymbol('+') || isSymbol('-') do
      val line = token.line
      val operator = if isSymbol('+') then Operator.ADD else Operator.SUBTRACT
      advance()
      result = operation(operator, result, term(depth), line)
    result

  private def term(depth: Int): Expression =
    var result = factor(depth)
    while isSymbol('*') || isSymbol('/') do
      val line = token.line
      val operator = if isSymbol('*') then Operator.MULTIPLY else Operator.DIVIDE
      advance()
      result = operation(operator, result, factor(depth), line)
    result

  private def factor(depth: Int): Expression =
    if isSymbol('-') then
      advance()
      Negation(primary(depth))
    else
      if isSymbol('+') then advance()
      primary(depth)

  private def primary(depth: Int): Expression = token match
    case s: Token.Symbol if s.char == '(' =>
      if depth == MaxDepth then unsupported(s"parentheses nested more than $MaxDepth deep", s.line)
      advance()
      val inner = expression(depth + 1)
      if !isSymbol(')') then unsupported(s"${describe(token)} where ) is expected", token.line)
      advance()
      inner
    case _ => operands.operand("COMPUTE")

private[frontend] object Formula:
  /** How deep parentheses can be nested. GnuCOBOL goes further than that. */
  private val MaxDepth = 100

  /** How many numbers GnuCOBOL can hold at the same time while it works out an expression. */
  private val MaxRegisters = 31

  /**
   * How many numbers GnuCOBOL holds at the same time. The left side of an operation goes into a register, and
   * the right side into the ones after it, unless it is a literal. A minus sign starts with a zero. A long
   * expression is deep on its left side, so that side does not recurse.
   */
  private def registers(expression: Expression): Int =
    var most = 1
    var next = Option(expression)
    while next.nonEmpty do
      next = next.get match
        case o: Operation =>
          most = most.max(1 + registersOnTheRight(o.right))
          Some(o.left)
        case n: Negation =>
          most = most.max(1 + registersOnTheRight(n.operand))
          None
        case _: (NumericLiteral | DataReference) => None
    most

  private def registersOnTheRight(expression: Expression): Int = expression match
    case _: NumericLiteral => 0
    case other             => registers(other)
