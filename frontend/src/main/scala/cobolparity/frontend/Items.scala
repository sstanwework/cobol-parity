package cobolparity.frontend

import cobolparity.frontend.Token.describe
import cobolparity.ir.{DataItem, DataReference, NumericType}

/** The data items of a program, and the names that stand for them in statements. */
private[frontend] final class Items(tokens: Tokens, declared: List[DataItem]):
  import tokens.*

  private val byName: Map[String, DataItem] = declared.map(item => item.name -> item).toMap

  def apply(reference: DataReference): DataItem = byName(reference.name)

  /** Reads a data name that a statement uses. It must be defined, and stand alone. */
  def reference(w: Token.Word): DataReference =
    if !byName.contains(w.upper) then unsupported(s"undefined data name ${w.text}", w.line)
    advance()
    if isWord("OF") || isWord("IN") then unsupported(s"qualified data name (${describe(token)})", token.line)
    DataReference(w.upper)

  /** Reads the name of a numeric item. `role` says what it is used for, in case it is not numeric. */
  def numericReference(w: Token.Word, role: String): DataReference =
    val item = reference(w)
    this(item).`type` match
      case _: NumericType => item
      case _              => unsupported(s"alphanumeric item ${item.name} as $role", w.line)
