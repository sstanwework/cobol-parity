package cobolparity.frontend

import cobolparity.frontend.Operands.operation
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
 * COMPUTE  receiver... = expression
 *
 * operand  = numeric-literal | numeric-item
 * receiver = numeric-item [ROUNDED]
 *
 * Any of them can go on with:
 * [[ON] SIZE ERROR statement...] [NOT [ON] SIZE ERROR statement...]    in either order
 * [END-verb]
 * }}}
 *
 * [[Formula]] reads the expression. A phrase or an END- word belongs to the last statement that can still take it.
 *
 * @param statements reads the statements of a SIZE ERROR phrase
 */
private[frontend] final class Arithmetic(tokens: Tokens, items: Items, statements: Body => List[Statement]):
  import Arithmetic.*
  import tokens.*

  private val operands = Operands(tokens, items)
  import operands.operand

  def add(): Statement =
    val line = token.line
    advance()
    val summands = operandList("ADD")
    if isWord("GIVING") then
      advance()
      Compute(sum(summands), receiverList("ADD").asJava, sizeError("ADD"), line)
    else
      expectWord("TO", "ADD")
      change(Operator.ADD, summands, "ADD", line)

  def subtract(): Statement =
    val line = token.line
    advance()
    val subtrahends = operandList("SUBTRACT")
    expectWord("FROM", "SUBTRACT")
    change(Operator.SUBTRACT, subtrahends, "SUBTRACT", line)

  def multiply(): Statement =
    val line = token.line
    advance()
    val factor = singleOperand("MULTIPLY")
    expectWord("BY", "MULTIPLY")
    change(Operator.MULTIPLY, List(factor), "MULTIPLY", line)

  def divide(): Statement =
    val line = token.line
    advance()
    val first = singleOperand("DIVIDE")
    if isWord("BY") then
      advance()
      val divisor = singleOperand("DIVIDE")
      if !isWord("GIVING") then unsupported("DIVIDE ... BY without GIVING", token.line)
      giving(Operator.DIVIDE, first.value, List(divisor), "DIVIDE", line)
    else
      expectWord("INTO", "DIVIDE")
      change(Operator.DIVIDE, List(first), "DIVIDE", line)

  def compute(): Statement =
    val line = token.line
    val (receivers, expression) = inFormula {
      advance()
      val receivers = receiverList("COMPUTE")
      if !isSymbol("=") then unsupported(s"COMPUTE with ${describe(token)} where = is expected", token.line)
      advance()
      (receivers, Formula(tokens, operands).parse())
    }
    Compute(expression, receivers.asJava, sizeError("COMPUTE"), line)

  /**
   * Reads what follows TO, FROM, BY or INTO. These are receivers that the operation changes, or with GIVING the
   * left side of the operation.
   */
  private def change(operator: Operator, right: List[Operand], verb: String, line: Int): Statement =
    token match
      case n: Token.Number =>
        advance()
        if !isWord("GIVING") then unsupported(s"numeric literal as receiver of $verb", n.line)
        giving(operator, n.value, right, verb, line)
      case _ =>
        val receivers = receiverList(verb)
        if isWord("REMAINDER") then unsupported("REMAINDER without GIVING", token.line)
        else if !isWord("GIVING") then Update(operator, sum(right), receivers.asJava, sizeError(verb), line)
        else
          receivers match
            case List(only) if !only.rounded => giving(operator, only.item, right, verb, line)
            case _ => unsupported(s"GIVING after the receivers of $verb", token.line)

  /** Reads GIVING and what follows it. */
  private def giving(operator: Operator, left: Expression, right: List[Operand], verb: String, line: Int): Statement =
    advance()
    val receivers = receiverList(verb)
    if operator == Operator.DIVIDE && isWord("REMAINDER") then
      if receivers.size > 1 then unsupported("REMAINDER after several receivers", token.line)
      advance()
      val remainder = receiver(verb).getOrElse(unsupported(s"${describe(token)} as receiver of REMAINDER", token.line))
      // GnuCOBOL accepts ROUNDED behind the remainder too, and does not round.
      DivideWithRemainder(left, right.head.value, receivers.head, remainder.item, sizeError(verb), line)
    else
      val result = operator match
        case Operator.ADD => operation(operator, left, sum(right), line)
        // Several operands are subtracted one after the other. It shows when GnuCOBOL's compiler works out the first.
        case _ => right.foldLeft(left)((result, next) => operation(operator, result, next.value, next.line))
      Compute(result, receivers.asJava, sizeError(verb), line)

  private def operandList(verb: String): List[Operand] =
    val found = ArrayBuffer(singleOperand(verb))
    while startsOperand do found += singleOperand(verb)
    found.toList

  private def singleOperand(verb: String): Operand =
    val line = token.line
    Operand(operand(verb), line)

  /** Operands added up from left to right. */
  private def sum(summands: List[Operand]): Expression =
    summands.tail.foldLeft(summands.head.value)((sum, next) => operation(Operator.ADD, sum, next.value, next.line))

  private def startsOperand: Boolean = token match
    case w: Token.Word => !DataNames.isReserved(w.upper) || Vocabulary.figurativeConstants(w.upper)
    case t             => t.isInstanceOf[Token.Number] || t.isInstanceOf[Token.Literal]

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
      phrases(negated) = statements(Body.SizeError)
    if isWord(s"END-$verb") then advance()
    SizeErrorPhrases(phrases.getOrElse(false, Nil).asJava, phrases.getOrElse(true, Nil).asJava)

  private def expectWord(word: String, verb: String): Unit =
    if !isWord(word) then unsupported(s"$verb with ${describe(token)} where $word is expected", token.line)
    advance()

private[frontend] object Arithmetic:
  /** An operand in front of TO, FROM, BY or INTO, or behind BY. */
  private final case class Operand(value: Expression, line: Int)
