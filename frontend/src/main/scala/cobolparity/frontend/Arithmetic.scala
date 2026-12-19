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
 * ADD      operand... TO receiver...                          size-error [END-ADD]
 * ADD      operand... [TO operand] GIVING receiver...         size-error [END-ADD]
 * SUBTRACT operand... FROM receiver...                        size-error [END-SUBTRACT]
 * SUBTRACT operand... FROM operand GIVING receiver...         size-error [END-SUBTRACT]
 *
 * operand  = numeric-literal | numeric-item
 * receiver = numeric-item [ROUNDED]
 * size-error = [[ON] SIZE ERROR statement...] [NOT [ON] SIZE ERROR statement...]    in either order
 * }}}
 *
 * A phrase or an END- word belongs to the last statement that can still take it.
 *
 * @param statements reads the statements of a SIZE ERROR phrase
 */
private[frontend] final class Arithmetic(tokens: Tokens, items: Items, statements: () => List[Statement]):
  import tokens.*

  def add(): Statement = addOrSubtract("ADD", Operator.ADD, "TO")

  def subtract(): Statement = addOrSubtract("SUBTRACT", Operator.SUBTRACT, "FROM")

  private def addOrSubtract(verb: String, operator: Operator, preposition: String): Statement =
    val line = token.line
    advance()
    val sum = sumOf(verb)
    if isWord("GIVING") && operator == Operator.ADD then giving(sum, verb, line)
    else
      expectWord(preposition, verb)
      token match
        case n: Token.Number =>
          advance()
          if !isWord("GIVING") then unsupported(s"numeric literal as receiver of $verb", n.line)
          giving(operation(operator, n.value, sum, n.line), verb, line)
        case _ =>
          val receivers = receiverList(verb)
          if !isWord("GIVING") then Update(operator, sum, receivers.asJava, sizeError(verb), line)
          else
            receivers match
              case List(only) if !only.rounded => giving(operation(operator, only.item, sum, line), verb, line)
              case _ => unsupported(s"GIVING after the receivers of $verb", token.line)

  /** Reads GIVING and the receivers that follow it. */
  private def giving(result: Expression, verb: String, line: Int): Statement =
    advance()
    Compute(result, receiverList(verb).asJava, sizeError(verb), line)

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
    var more = true
    while more do
      token match
        case w: Token.Word if !DataNames.isReserved(w.upper) =>
          val item = items.numericReference(w, s"receiver of $verb")
          val rounded = isWord("ROUNDED")
          if rounded then
            advance()
            if isWord("MODE") then unsupported("ROUNDED MODE", token.line)
          receivers += Receiver(item, rounded)
        case _ => more = false
    if receivers.isEmpty then unsupported(s"${describe(token)} as receiver of $verb", token.line)
    receivers.toList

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
