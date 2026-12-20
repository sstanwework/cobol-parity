package cobolparity.frontend

import cobolparity.frontend.Token.describe
import cobolparity.ir.{Continue, Exit, GoTo, GoToDepending, Statement}

import scala.collection.mutable.ArrayBuffer
import scala.jdk.CollectionConverters.*

/**
 * Parses the statements that go on somewhere else:
 *
 * {{{
 * GO [TO] paragraph
 * GO [TO] paragraph... DEPENDING [ON] numeric-item
 * EXIT [PARAGRAPH | SECTION | PERFORM [CYCLE]]
 * }}}
 *
 * EXIT alone does nothing.
 *
 * @param isInline whether the current token is in an inline PERFORM
 */
private[frontend] final class Jumps(
    tokens: Tokens,
    items: Items,
    procedures: Procedures,
    isInline: () => Boolean,
):
  import tokens.*

  def goTo(): Statement =
    val line = token.line
    advance()
    if isWord("TO") then advance()
    token match
      case _: Token.Period => unsupported("GO TO without a paragraph", line)
      case _               => ()
    val targets = ArrayBuffer(procedures.reference())
    while procedures.startsReference do targets += procedures.reference()
    if isWord("DEPENDING") then
      advance()
      if isWord("ON") then advance()
      token match
        case w: Token.Word if !DataNames.isReserved(w.upper) =>
          GoToDepending(targets.asJava, items.numericReference(w, "the number of GO TO ... DEPENDING ON"), line)
        case t => unsupported(s"GO TO ... DEPENDING ON ${describe(t)}", t.line)
    else if targets.size > 1 then unsupported("GO TO with several paragraphs and without DEPENDING ON", line)
    else GoTo(targets.head, line)

  def exit(): Statement =
    val line = token.line
    advance()
    val part = token match
      case w: Token.Word if w.upper == "PARAGRAPH" => Some(Exit.Part.PARAGRAPH)
      case w: Token.Word if w.upper == "SECTION"   => Some(Exit.Part.SECTION)
      case w: Token.Word if w.upper == "PERFORM" =>
        if !isInline() then unsupported("EXIT PERFORM outside of an inline PERFORM", w.line)
        Some(if isWord("CYCLE", 1) then Exit.Part.PERFORM_CYCLE else Exit.Part.PERFORM)
      case w: Token.Word if Set("PROGRAM", "FUNCTION", "METHOD")(w.upper) => unsupported(s"EXIT ${w.upper}", w.line)
      case _ => None
    part match
      case Some(left) =>
        advance()
        if left == Exit.Part.PERFORM_CYCLE then advance()
        Exit(left, line)
      case None => Continue(line)
