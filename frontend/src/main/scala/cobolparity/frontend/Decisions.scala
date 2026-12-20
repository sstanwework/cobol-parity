package cobolparity.frontend

import cobolparity.ir.{Branch, Choice, Statement}

import scala.jdk.CollectionConverters.*

/**
 * Parses the statements that decide what runs next:
 *
 * {{{
 * IF condition [THEN] statement... [ELSE statement...] [END-IF]
 * }}}
 *
 * An ELSE belongs to the last IF that has none yet. Without END-IF, the statement ends where no other statement
 * follows.
 *
 * @param statements reads the statements of a branch
 */
private[frontend] final class Decisions(tokens: Tokens, items: Items, statements: Body => List[Statement]):
  import tokens.*

  private val conditions = Conditions(tokens, items)

  def ifStatement(): Choice =
    val line = token.line
    val condition = conditions.condition()
    if isWord("THEN") then advance()
    val branch = Branch(condition, statements(Body.If).asJava)
    val otherwise =
      if isWord("ELSE") then
        advance()
        statements(Body.Else)
      else Nil
    if isWord("END-IF") then advance()
    Choice(List(branch).asJava, otherwise.asJava, line)
