package cobolparity.frontend

import cobolparity.frontend.Token.describe
import cobolparity.ir.{AlphanumericLiteral, CharacterClass, Condition, Operator, RelationalOperator}
import cobolparity.ir.RelationalOperator.*

/**
 * Reads conditions:
 *
 * {{{
 * condition = side relation side
 *           | item [IS] [NOT] {NUMERIC | ALPHABETIC | ALPHABETIC-LOWER | ALPHABETIC-UPPER}
 *           | side [IS] [NOT] {POSITIVE | NEGATIVE | ZERO}
 *           | condition-name | NOT condition | ( condition )
 *           | condition {AND | OR} condition
 * relation  = [IS] [NOT] {= | < | > | <= | >= | <>}
 *           | [IS] [NOT] {EQUAL | EQUALS} [TO]
 *           | [IS] [NOT] {GREATER | LESS} [THAN] [OR {EQUAL | EQUALS} [TO]]
 *           | [IS] {> | < | {GREATER | LESS} [THAN]} OR {{EQUAL | EQUALS} [TO] | =}
 * side      = expression | item | literal | SPACE | SPACES | ZERO | ZEROS | ZEROES
 * }}}
 *
 * Behind AND and OR, the left side can be missing, and the relation as well. [[ConditionStack]] says what is meant.
 */
private[frontend] final class Conditions(tokens: Tokens, items: Items, operands: Operands):
  import Conditions.*
  import tokens.*

  private val comparisons = Comparisons(items)

  /** Moves past the current word and reads the condition behind it. */
  def condition(): Condition = inFormula {
    advance()
    whole()
  }

  /** Reads a condition from the current token on. That token has been read as a part of a formula. */
  def whole(): Condition = part() match
    case truth: Truth => truth.condition
    case value: Value => unsupported(ConditionStack.NoCondition, value.line)

  /** Reads a condition, or something to compare, like [[whole]]. */
  def part(): Part =
    val stack = ConditionStack(comparisons, operands)
    while read(stack) do ()
    stack.finish(token)

  /** Reads the next token onto the stack, with those that belong to it. Returns whether it is part of a condition. */
  private def read(stack: ConditionStack): Boolean = token match
    case n: Token.Number =>
      stack.operand(Value(n.value, n.line), n)
      advance()
      true
    case l: Token.Literal =>
      stack.operand(Value(AlphanumericLiteral(l.value), l.line), l)
      advance()
      true
    case s: Token.Symbol =>
      readSymbol(s, stack)
      true
    case w: Token.Word                                 => readWord(w, stack)
    case _: (Token.Period | Token.Picture | Token.End) => false

  private def readSymbol(symbol: Token.Symbol, stack: ConditionStack): Unit =
    // What stands in a subscript does not have to be readable here, so this comes before the next token.
    if symbol.text == "(" then stack.open(symbol.line)
    advance()
    symbol.text match
      case "("  => ()
      case ")"  => stack.close(symbol.line)
      case "+"  => stack.calculate(Operator.ADD)
      case "-"  => stack.calculate(Operator.SUBTRACT)
      case "*"  => stack.calculate(Operator.MULTIPLY)
      case "/"  => stack.calculate(Operator.DIVIDE)
      case "="  => stack.compare(EQUAL)
      case "<>" => stack.compare(NOT_EQUAL)
      case "<=" => stack.compare(LESS_OR_EQUAL)
      case ">=" => stack.compare(GREATER_OR_EQUAL)
      case "<"  => stack.compare(if orEqual(symbol, stack) then LESS_OR_EQUAL else LESS)
      case ">"  => stack.compare(if orEqual(symbol, stack) then GREATER_OR_EQUAL else GREATER)

  private def readWord(word: Token.Word, stack: ConditionStack): Boolean =
    word.upper match
      case "IS" =>
        advance()
        val next = peek(if isWord("NOT") then 1 else 0)
        if !followsIs(next) then unsupported(s"IS followed by ${describe(next)}", next.line)
      // Behind UNTIL, the other phrase of an arithmetic statement can follow the condition.
      case "NOT" if startsSizeError => return false
      case "NOT" =>
        advance()
        stack.not()
      case "AND" =>
        advance()
        stack.and()
      case "OR" =>
        advance()
        stack.or()
      case "EQUAL" | "EQUALS" =>
        advance()
        if isWord("TO") then advance()
        stack.compare(EQUAL)
      case "GREATER" | "LESS" =>
        advance()
        if isWord("THAN") then
          expectSpaceBehind(s"${word.upper} THAN")
          advance()
        val equal = isWord("OR")
        if equal then
          checkOrEqual(word, stack.endsWithNot)
          skipOrEqual()
        if word.upper == "GREATER" then stack.compare(if equal then GREATER_OR_EQUAL else GREATER)
        else stack.compare(if equal then LESS_OR_EQUAL else LESS)
      case upper if classes.contains(upper) =>
        advance()
        stack.classCondition(classes(upper), word.line)
      case "POSITIVE" =>
        advance()
        stack.signCondition(GREATER, word.line)
      case "NEGATIVE" =>
        advance()
        stack.signCondition(LESS, word.line)
      case "ZERO" | "ZEROS" | "ZEROES" =>
        advance()
        stack.zero(word)
      case upper if Vocabulary.supportedFigurative(upper).nonEmpty =>
        stack.operand(Value(Vocabulary.supportedFigurative(upper).get, word.line), word)
        advance()
      case "ALL"      => unsupported("ALL literal in a condition", word.line)
      case "FUNCTION" => unsupported("FUNCTION in a condition", word.line)
      case upper if Vocabulary.figurativeConstants(upper) =>
        unsupported(s"figurative constant $upper in a condition", word.line)
      case upper if !DataNames.isReserved(upper) =>
        items.named(word) match
          case Named.Condition(name, item) => stack.conditionName(name, item, word)
          case Named.Data(item)            => stack.operand(Value(item, word.line), word)
      case _ => return false
    true

  /** Reads the rest of `> OR EQUAL`, if it is there. GnuCOBOL does not take it behind NOT. */
  private def orEqual(symbol: Token.Symbol, stack: ConditionStack): Boolean =
    if !isWord("OR") then false
    else if stack.endsWithNot then unsupported(s"NOT ${symbol.text} OR", symbol.line)
    else skipOrEqual()

  /**
   * Rejects what GnuCOBOL does not take behind GREATER or LESS. All the words up to EQUAL TO are one for it if a space
   * follows. If they are not, it takes the first ones for the operator, and that works only without TO and NOT.
   */
  private def checkOrEqual(first: Token.Word, negated: Boolean): Unit =
    if isWord("TO", 2) then expectSpaceBehind("OR EQUAL TO", 2)
    else if negated then
      if isSymbol("=", 1) then unsupported(s"NOT ${first.upper} OR =", first.line)
      expectSpaceBehind(s"NOT ${first.upper} OR EQUAL", 1)

  private def expectSpaceBehind(words: String, distance: Int = 0): Unit = peek(distance) match
    case w: Token.Word if !w.spaceBehind => unsupported(s"$words without a space behind it", w.line)
    case _                               => ()

  /** Moves past OR EQUAL TO, or past OR =. Any other OR does not belong here. */
  private def skipOrEqual(): Boolean =
    advance()
    if isSymbol("=") then advance()
    else if isWord("EQUAL") || isWord("EQUALS") then
      advance()
      if isWord("TO") then advance()
    else unsupported(s"OR followed by ${describe(token)} in a comparison", token.line)
    true

private[frontend] object Conditions:
  private val classes: Map[String, CharacterClass] = Map(
    "NUMERIC" -> CharacterClass.NUMERIC,
    "ALPHABETIC" -> CharacterClass.ALPHABETIC,
    "ALPHABETIC-LOWER" -> CharacterClass.ALPHABETIC_LOWER,
    "ALPHABETIC-UPPER" -> CharacterClass.ALPHABETIC_UPPER,
  )

  /** Whether IS, or IS NOT, can stand in front of a token. */
  private def followsIs(token: Token): Boolean = token match
    case s: Token.Symbol => Set("=", "<", ">", "<=", ">=", "<>")(s.text)
    case w: Token.Word =>
      classes.contains(w.upper) ||
      Set("EQUAL", "EQUALS", "GREATER", "LESS", "POSITIVE", "NEGATIVE", "ZERO", "ZEROS", "ZEROES")(w.upper)
    case _ => false
