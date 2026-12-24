package cobolparity.frontend

import cobolparity.ir.NumericLiteral

import java.util.Locale

/** A token of the subset. `line` is the 1-based physical line where the token starts. */
private[frontend] sealed trait Token:
  def line: Int

private[frontend] object Token:
  /**
   * A COBOL word, spelled as in the source. Keywords compare on `upper`.
   *
   * @param spaceBehind whether a space or the end of the line follows. In a formula, a parenthesis or a sign can follow
   */
  final case class Word(text: String, line: Int, spaceBehind: Boolean = true) extends Token:
    val upper: String = text.toUpperCase(Locale.ROOT)

  /** An alphanumeric literal's content: delimiters removed, doubled delimiters reduced. */
  final case class Literal(value: String, line: Int) extends Token

  /** A numeric literal. An unsigned one without a decimal point can also be a level number. */
  final case class Number(value: NumericLiteral, line: Int) extends Token

  /** The picture string after PIC or PICTURE. It keeps no period, comma or semicolon that ends it. */
  final case class Picture(text: String, line: Int) extends Token:
    val upper: String = text.toUpperCase(Locale.ROOT)

  /** A separator period. */
  final case class Period(line: Int) extends Token

  /**
   * An operator, a parenthesis or a colon. Outside of formulas and conditions there are only those of subscripts and
   * reference modifications.
   *
   * @param spaceBehind whether a space or the end of the line follows
   */
  final case class Symbol(text: String, line: Int, spaceBehind: Boolean = true) extends Token

  /** End of source. */
  final case class End(line: Int) extends Token

  /** How a token is named in a diagnostic. */
  def describe(token: Token): String = token match
    case w: Word    => w.upper
    case _: Literal => "alphanumeric literal"
    case _: Number  => "numeric literal"
    case _: Picture => "picture string"
    case _: Period  => "period"
    case s: Symbol  => if s.text == "(" || s.text == ")" then "parenthesis" else s"'${s.text}'"
    case _: End     => "end of source"
