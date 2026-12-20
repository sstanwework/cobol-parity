package cobolparity.frontend

import cobolparity.frontend.Token.describe
import cobolparity.ir.{DataItem, DataReference, NumericType}

/** The data items and condition names of a program, and the names that stand for them in statements. */
private[frontend] final class Items(tokens: Tokens, declarations: Declarations):
  import tokens.*

  private val byName: Map[String, DataItem] = declarations.items.map(item => item.name -> item).toMap
  private val conditionNames: Map[String, ConditionName] =
    declarations.conditionNames.map(condition => condition.name -> condition).toMap

  def apply(reference: DataReference): DataItem = byName(reference.name)

  /** Whether an item or a condition has this name, in capitals. */
  def isDefined(name: String): Boolean = byName.contains(name) || conditionNames.contains(name)

  /** Reads a data name that a statement uses. It must be defined, and stand alone. */
  def reference(w: Token.Word): DataReference =
    if conditionNames.contains(w.upper) then unsupported(s"condition name ${w.upper} as a data name", w.line)
    if !byName.contains(w.upper) then unsupported(s"undefined data name ${w.text}", w.line)
    skipName()
    DataReference(w.upper)

  /** Reads a condition name, if `w` is one. */
  def conditionName(w: Token.Word): Option[ConditionName] =
    val found = conditionNames.get(w.upper)
    if found.nonEmpty then skipName()
    found

  private def skipName(): Unit =
    advance()
    if isWord("OF") || isWord("IN") then unsupported(s"qualified data name (${describe(token)})", token.line)

  /** Reads the name of a numeric item. `role` says what it is used for, in case it is not numeric. */
  def numericReference(w: Token.Word, role: String): DataReference =
    val item = reference(w)
    this(item).`type` match
      case _: NumericType => item
      case _              => unsupported(s"alphanumeric item ${item.name} as $role", w.line)
