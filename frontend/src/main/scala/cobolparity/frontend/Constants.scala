package cobolparity.frontend

import cobolparity.ir.{NumericLiteral, Operator}

import java.math.{BigDecimal, BigInteger}

/**
 * Operations on two literals. GnuCOBOL's compiler works them out, and the scale of its result decides how many
 * digits a later division keeps. So the same operations are worked out here, with the same scale.
 *
 * GnuCOBOL does this in 64 bits and does not notice an overflow. An operation that needs more than 18 digits on
 * the way is therefore rejected.
 */
private[frontend] object Constants:
  private val Limit = BigInteger.TEN.pow(18)

  /** The result, or None if GnuCOBOL leaves the operation to the running program. */
  def fold(operator: Operator, left: NumericLiteral, right: NumericLiteral, line: Int): Option[NumericLiteral] =
    val a = inRange(value(left), line)
    val b = inRange(value(right), line)
    operator match
      case Operator.ADD | Operator.SUBTRACT =>
        val scale = a.scale.max(b.scale)
        inRange(a.setScale(scale), line)
        inRange(b.setScale(scale), line)
        Some(if operator == Operator.ADD then a.add(b) else a.subtract(b)).map(result(_, line))
      case Operator.MULTIPLY => Some(result(a.multiply(b), line))
      case Operator.DIVIDE   => divide(a, b, line).map(result(_, line))

  /** A division is worked out only if it comes out even, and zero only without decimal places. */
  private def divide(dividend: BigDecimal, divisor: BigDecimal, line: Int): Option[BigDecimal] =
    if divisor.signum == 0 then None
    else if dividend.signum == 0 && (dividend.scale > 0 || divisor.scale > 0) then None
    else
      val aligned = inRange(dividend.setScale(dividend.scale.max(divisor.scale)), line)
      val parts = aligned.unscaledValue.divideAndRemainder(divisor.unscaledValue)
      if parts(1).signum != 0 then None else Some(BigDecimal(parts(0), aligned.scale - divisor.scale))

  private def inRange(number: BigDecimal, line: Int): BigDecimal =
    if number.unscaledValue.abs.compareTo(Limit) >= 0 then
      unsupported("operation on two literals that takes more than 18 digits", line)
    number

  /** The literal for a result, without zeros at the end of its decimal places. Zero keeps all of its places. */
  private def result(number: BigDecimal, line: Int): NumericLiteral =
    inRange(number, line)
    var value = number.unscaledValue
    var scale = number.scale
    while scale > 0 && value.signum != 0 && value.mod(BigInteger.TEN).signum == 0 do
      value = value.divide(BigInteger.TEN)
      scale -= 1
    val digits = value.abs.toString
    val sign = if value.signum < 0 then NumericLiteral.Sign.MINUS else NumericLiteral.Sign.NONE
    NumericLiteral(sign, "0" * (scale - digits.length) + digits, scale)

  private def value(literal: NumericLiteral): BigDecimal =
    val digits = BigInteger(literal.digits)
    BigDecimal(if literal.sign == NumericLiteral.Sign.MINUS then digits.negate else digits, literal.scale)
