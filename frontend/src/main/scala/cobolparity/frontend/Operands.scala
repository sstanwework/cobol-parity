package cobolparity.frontend

import cobolparity.frontend.Token.describe
import cobolparity.ir.{Expression, NumericLiteral, Operation, Operator}

/**
 * Reads the single numbers that arithmetic statements calculate with, and puts operations together.
 *
 * @param foldsLiterals whether an operation on two literals is worked out here, as GnuCOBOL's compiler does it
 */
private[frontend] final class Operands(tokens: Tokens, items: Items, foldsLiterals: Boolean):
  import tokens.*

  /** Reads a numeric literal or the name of a numeric item. `verb` is the statement it stands in. */
  def operand(verb: String): Expression = token match
    case n: Token.Number =>
      advance()
      n.value
    case w: Token.Word if !DataNames.isReserved(w.upper) => items.numericReference(w, s"operand of $verb")
    case w: Token.Word if w.upper == "CORRESPONDING" || w.upper == "CORR" =>
      unsupported(s"$verb CORRESPONDING", w.line)
    case w: Token.Word if Vocabulary.figurativeConstants(w.upper) =>
      unsupported(s"figurative constant ${w.upper} in $verb", w.line)
    case t => unsupported(s"${describe(t)} as operand of $verb", t.line)

  /** An operation, or its result if both sides are literals and GnuCOBOL's compiler works it out. */
  def operation(operator: Operator, left: Expression, right: Expression, line: Int): Expression =
    (left, right) match
      case (a: NumericLiteral, b: NumericLiteral) if foldsLiterals =>
        Constants.fold(operator, a, b, line).getOrElse(Operation(operator, a, b))
      case _ => Operation(operator, left, right)
