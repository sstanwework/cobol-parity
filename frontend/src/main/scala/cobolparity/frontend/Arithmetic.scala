package cobolparity.frontend

import cobolparity.frontend.Token.describe
import cobolparity.ir.*

import scala.collection.mutable
import scala.collection.mutable.ArrayBuffer
import scala.jdk.CollectionConverters.*

/**
 * Parses the arithmetic statements:
 *
 * {{{
 * ADD      operand... TO receiver...
 * ADD      operand... [TO operand] GIVING receiver...
 * SUBTRACT operand... FROM receiver...
 * SUBTRACT operand... FROM operand GIVING receiver...
 * MULTIPLY operand BY receiver...
 * MULTIPLY operand BY operand GIVING receiver...
 * DIVIDE   operand INTO receiver...
 * DIVIDE   operand {INTO | BY} operand GIVING receiver...
 * DIVIDE   operand {INTO | BY} operand GIVING receiver REMAINDER receiver
 *
 * operand  = numeric-literal | numeric-item
 * receiver = numeric-item [ROUNDED]
 *
 * Any of them can go on with:
 * [[ON] SIZE ERROR statement...] [NOT [ON] SIZE ERROR statement...]    in either order
 * [END-verb]
 * }}}
 *
 * A phrase or an END- word belongs to the last statement that can still take it.
 *
 * @param statements reads the statements of a SIZE ERROR phrase
 */
private[frontend] final class Arithmetic(tokens: Tokens, items: Items, statements: () => List[Statement]):
  import tokens.*

  def add(): Statement =
    val line = token.line
    advance()
    val sum = sumOf("ADD")
    if isWord("GIVING") then
      advance()
      Compute(sum, receiverList("ADD").asJava, sizeError("ADD"), line)
    else
      expectWord("TO", "ADD")
      change(Operator.ADD, sum, "ADD", line)

  def subtract(): Statement =
    val line = token.line
    advance()
    val sum = sumOf("SUBTRACT")
    expectWord("FROM", "SUBTRACT")
    change(Operator.SUBTRACT, sum, "SUBTRACT", line)

  def multiply(): Statement =
    val line = token.line
    advance()
    val factor = operand("MULTIPLY")
    expectWord("BY", "MULTIPLY")
    change(Operator.MULTIPLY, factor, "MULTIPLY", line)

  def divide(): Statement =
    val line = token.line
    advance()
    val first = operand("DIVIDE")
    if isWord("BY") then
      advance()
      val divisor = operand("DIVIDE")
      if !isWord("GIVING") then unsupported("DIVIDE ... BY without GIVING", token.line)
      giving(Operator.DIVIDE, first, divisor, "DIVIDE", line)
    else
      expectWord("INTO", "DIVIDE")
      change(Operator.DIVIDE, first, "DIVIDE", line)

  /**
   * Reads what follows TO, FROM, BY or INTO. These are receivers that the operation changes, or with GIVING the
   * left side of the operation.
   */
  private def change(operator: Operator, right: Expression, verb: String, line: Int): Statement =
    token match
      case n: Token.Number =>
        advance()
        if !isWord("GIVING") then unsupported(s"numeric literal as receiver of $verb", n.line)
        giving(operator, n.value, right, verb, line)
      case _ =>
        val receivers = receiverList(verb)
        if isWord("REMAINDER") then unsupported("REMAINDER without GIVING", token.line)
        else if !isWord("GIVING") then Update(operator, right, receivers.asJava, sizeError(verb), line)
        else
          receivers match
            case List(only) if !only.rounded => giving(operator, only.item, right, verb, line)
            case _ => unsupported(s"GIVING after the receivers of $verb", token.line)

  /** Reads GIVING and what follows it. */
  private def giving(operator: Operator, left: Expression, right: Expression, verb: String, line: Int): Statement =
    advance()
    val receivers = receiverList(verb)
    if operator == Operator.DIVIDE && isWord("REMAINDER") then
      if receivers.size > 1 then unsupported("REMAINDER after several receivers", token.line)
      advance()
      val remainder = receiver(verb).getOrElse(unsupported(s"${describe(token)} as receiver of REMAINDER", token.line))
      // GnuCOBOL accepts ROUNDED behind the remainder too, and does not round.
      DivideWithRemainder(left, right, receivers.head, remainder.item, sizeError(verb), line)
    else Compute(operation(operator, left, right, line), receivers.asJava, sizeError(verb), line)

  /** Reads one or more operands. Several of them are added up from left to right. */
  private def sumOf(verb: String): Expression =
    var sum = operand(verb)
    while startsOperand do
      val line = token.line
      sum = operation(Operator.ADD, sum, operand(verb), line)
    sum

  private def startsOperand: Boolean = token match
    case w: Token.Word => !DataNames.isReserved(w.upper) || Vocabulary.figurativeConstants(w.upper)
    case t             => t.isInstanceOf[Token.Number] || t.isInstanceOf[Token.Literal]

  private def operand(verb: String): Expression = token match
    case n: Token.Number =>
      advance()
      n.value
    case w: Token.Word if !DataNames.isReserved(w.upper) => items.numericReference(w, s"operand of $verb")
    case w: Token.Word if w.upper == "CORRESPONDING" || w.upper == "CORR" =>
      unsupported(s"$verb CORRESPONDING", w.line)
    case w: Token.Word if Vocabulary.figurativeConstants(w.upper) =>
      unsupported(s"figurative constant ${w.upper} in $verb", w.line)
    case t => unsupported(s"${describe(t)} as operand of $verb", t.line)

  private def receiverList(verb: String): List[Receiver] =
    val receivers = ArrayBuffer[Receiver]()
    var next = receiver(verb)
    while next.nonEmpty do
      receivers ++= next
      next = receiver(verb)
    if receivers.isEmpty then unsupported(s"${describe(token)} as receiver of $verb", token.line)
    receivers.toList

  private def receiver(verb: String): Option[Receiver] = token match
    case w: Token.Word if !DataNames.isReserved(w.upper) =>
      val item = items.numericReference(w, s"receiver of $verb")
      val rounded = isWord("ROUNDED")
      if rounded then
        advance()
        if isWord("MODE") then unsupported("ROUNDED MODE", token.line)
      Some(Receiver(item, rounded))
    case _ => None

  /** Reads the SIZE ERROR phrases and the END- word of `verb`, as far as they are there. */
  private def sizeError(verb: String): SizeErrorPhrases =
    val phrases = mutable.Map[Boolean, List[Statement]]()
    // GnuCOBOL takes each phrase once. A second one belongs to a statement further out.
    while startsSizeError && !phrases.contains(isWord("NOT")) do
      val negated = skipSizeError()
      phrases(negated) = statements()
    if isWord(s"END-$verb") then advance()
    SizeErrorPhrases(phrases.getOrElse(false, Nil).asJava, phrases.getOrElse(true, Nil).asJava)

  private def expectWord(word: String, verb: String): Unit =
    if !isWord(word) then unsupported(s"$verb with ${describe(token)} where $word is expected", token.line)
    advance()

  /** An operation, or its result if both sides are literals and GnuCOBOL's compiler works it out. */
  private def operation(operator: Operator, left: Expression, right: Expression, line: Int): Expression =
    (left, right) match
      case (a: NumericLiteral, b: NumericLiteral) =>
        Constants.fold(operator, a, b, line).getOrElse(Operation(operator, a, b))
      case _ => Operation(operator, left, right)
