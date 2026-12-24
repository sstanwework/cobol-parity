package cobolparity.frontend

import cobolparity.frontend.Token.describe
import cobolparity.ir.*

import scala.collection.mutable.ArrayBuffer
import scala.jdk.CollectionConverters.*

/**
 * Parses PERFORM, with the range somewhere else or with statements of its own:
 *
 * {{{
 * PERFORM paragraph [{THRU | THROUGH} paragraph] [loop]
 * PERFORM [loop] statement... END-PERFORM
 *
 * loop  = {whole-literal | whole-item} TIMES
 *       | [test] UNTIL condition
 *       | [test] VARYING level [AFTER level]...
 * test  = [WITH] TEST {BEFORE | AFTER}
 * level = numeric-item FROM start BY step UNTIL condition
 * start = numeric-literal | numeric-item | ZERO | ZEROS | ZEROES
 * step  = numeric-literal | numeric-item
 * }}}
 *
 * @param statements reads the statements in front of END-PERFORM
 */
private[frontend] final class Performs(
    tokens: Tokens,
    items: Items,
    operands: Operands,
    procedures: Procedures,
    statements: Body => List[Statement],
):
  import Performs.*
  import tokens.*

  private val conditions = Conditions(tokens, items, operands)
  /** How many inline PERFORMs the current token is in. */
  private var open = 0

  /** Whether the current token stands between PERFORM and END-PERFORM. */
  def isInline: Boolean = open > 0

  def perform(): Statement =
    val line = token.line
    advance()
    if isWord("FOREVER") then unsupported("PERFORM FOREVER", line)
    // A name in front of TIMES is that of an item, and a number there is the count. The item can be qualified and
    // have subscripts, as in PERFORM N OF T(I) TIMES, so TIMES is looked for behind all of that.
    if procedures.startsReference && !isWord("TIMES", behindName) then
      val first = procedures.reference()
      val last =
        if isWord("THRU") || isWord("THROUGH") then
          advance()
          procedures.reference()
        else first
      Perform(first, last, loop(line), line)
    else inlinePerform(line)

  /** How far behind the current token the next one lies that is no part of a name with qualifiers and parentheses. */
  private def behindName: Int =
    var distance = 1
    var depth = 0
    var done = false
    while !done do
      peek(distance) match
        case s: Token.Symbol if s.text == "("                    => depth += 1
        case s: Token.Symbol if s.text == ")" && depth > 0       => depth -= 1
        case _: (Token.Period | Token.End)                       => done = true
        case _ if depth > 0                                      => ()
        case w: Token.Word if w.upper == "OF" || w.upper == "IN" => distance += 1
        case _                                                   => done = true
      if !done then distance += 1
    distance

  private def inlinePerform(line: Int): InlinePerform =
    val repeated = loop(line)
    open += 1
    val body = statements(Body.Perform)
    open -= 1
    if !isWord("END-PERFORM") then
      unsupported(s"inline PERFORM with ${describe(token)} where END-PERFORM is expected", token.line)
    advance()
    InlinePerform(body.asJava, repeated, line)

  private def loop(line: Int): Loop =
    if startsCount then times()
    else
      val testAfter = test()
      token match
        case w: Token.Word if w.upper == "UNTIL"           => Until(testAfter.getOrElse(false), until())
        case w: Token.Word if w.upper == "VARYING"         => Varying(testAfter.getOrElse(false), levels(line).asJava)
        case t if testAfter.nonEmpty =>
          unsupported(s"PERFORM with ${describe(t)} where UNTIL or VARYING is expected", t.line)
        case _ => Once.ONCE

  // TIMES

  private def startsCount: Boolean = token match
    case _: (Token.Number | Token.Literal) => true
    // A figurative constant is no count, but nothing else starts with one.
    case w: Token.Word => !DataNames.isReserved(w.upper) || Vocabulary.supportedFigurative(w.upper).nonEmpty
    case _                                 => false

  private def times(): Times =
    val line = token.line
    val count: Count = token match
      case n: Token.Number =>
        advance()
        if n.value.scale > 0 then unsupported("PERFORM ... TIMES with decimal places", line)
        val number = BigInt(n.value.digits)
        if n.value.sign == NumericLiteral.Sign.MINUS then unsupported("PERFORM ... TIMES with a negative literal", line)
        if number > MaxCount then unsupported(s"PERFORM ... TIMES with a literal above $MaxCount", line)
        n.value
      case w: Token.Word if !DataNames.isReserved(w.upper) =>
        val item = items.numericReference(w, "the count of PERFORM ... TIMES")
        items(item).`type` match
          case n: NumericType if n.scale > 0 =>
            unsupported(s"item ${item.name} with decimal places as the count of PERFORM ... TIMES", line)
          case _ => item
      case t => unsupported(s"${describe(t)} as the count of PERFORM ... TIMES", line)
    if !isWord("TIMES") then unsupported(s"PERFORM with ${describe(token)} where TIMES is expected", token.line)
    advance()
    Times(count)

  // UNTIL and VARYING

  /** Reads TEST BEFORE or TEST AFTER, if it is there. Returns whether it is TEST AFTER. */
  private def test(): Option[Boolean] =
    val isThere = isWord("TEST") || isWord("WITH") && isWord("TEST", 1)
    if !isThere then None
    else
      if isWord("WITH") then advance()
      advance()
      if !isWord("BEFORE") && !isWord("AFTER") then
        unsupported(s"TEST with ${describe(token)} where BEFORE or AFTER is expected", token.line)
      val isAfter = isWord("AFTER")
      advance()
      Some(isAfter)

  /** A formula can start behind UNTIL, so the token there has to be read as a part of one. */
  private def until(): Condition = inFormula {
    if isWord("EXIT", 1) then unsupported("PERFORM UNTIL EXIT", token.line)
    conditions.condition()
  }

  private def levels(line: Int): List[Level] =
    val levels = ArrayBuffer[Level]()
    while
      if levels.size == MaxLevels then
        unsupported(s"PERFORM VARYING with more than ${MaxLevels - 1} AFTER phrases", token.line)
      advance()
      levels += level(line)
      isWord("AFTER")
    do ()
    levels.toList

  /** The start is a MOVE and the step an ADD, as GnuCOBOL does it. */
  private def level(line: Int): Level =
    val item = token match
      case w: Token.Word if !DataNames.isReserved(w.upper) =>
        items.numericReference(w, "the item of PERFORM VARYING")
      case t => unsupported(s"${describe(t)} as the item of PERFORM VARYING", t.line)
    expectWord("FROM")
    val start = Move(from(), List(item).asJava, line)
    if isWord("UNTIL") then unsupported("PERFORM VARYING without BY", token.line)
    expectWord("BY")
    val step = Update(Operator.ADD, by(), List(Receiver(item, false)).asJava, SizeErrorPhrases.NONE, line)
    if !isWord("UNTIL") then unsupported(s"VARYING with ${describe(token)} where UNTIL is expected", token.line)
    Level(start, step, until())

  private def expectWord(word: String): Unit =
    if !isWord(word) then unsupported(s"VARYING with ${describe(token)} where $word is expected", token.line)
    advance()

  private def from(): Sender = token match
    case n: Token.Number =>
      advance()
      n.value
    case w: Token.Word if Vocabulary.supportedFigurative(w.upper).contains(FigurativeConstant.ZERO) =>
      advance()
      FigurativeConstant.ZERO
    case w: Token.Word if !DataNames.isReserved(w.upper) => items.numericReference(w, "the start of PERFORM VARYING")
    case t => unsupported(s"${describe(t)} as the start of PERFORM VARYING", t.line)

  private def by(): Expression = token match
    case n: Token.Number =>
      advance()
      val digits = BigInt(n.value.digits)
      if digits == 0 then unsupported("PERFORM VARYING with BY 0", n.line)
      val most = if n.value.sign == NumericLiteral.Sign.MINUS then MaxStep + 1 else MaxStep
      if digits > most then unsupported(s"PERFORM VARYING with a step whose digits are above $most", n.line)
      n.value
    case w: Token.Word if !DataNames.isReserved(w.upper) => items.numericReference(w, "the step of PERFORM VARYING")
    case t => unsupported(s"${describe(t)} as the step of PERFORM VARYING", t.line)

private[frontend] object Performs:
  /** GnuCOBOL reads a count in 64 bits. */
  private val MaxCount = BigInt(Long.MaxValue)
  /** It does not compile a literal as a step if the digits, without the decimal point, do not fit in 32 bits. */
  private val MaxStep = BigInt(Int.MaxValue)
  /** VARYING and three times AFTER. */
  private val MaxLevels = 4
