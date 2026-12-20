package cobolparity.frontend

import cobolparity.ir.{AlphanumericLiteral, DataItem, DataReference, FigurativeConstant, NumericLiteral}

/** What a VALUE clause can have. */
private[frontend] type LiteralValue = NumericLiteral | AlphanumericLiteral | FigurativeConstant

/** One value of a condition name, or all those from `low` to `high`. */
private[frontend] final case class ValueRange(low: LiteralValue, high: Option[LiteralValue])

/**
 * A level 88 entry: a name for the question whether an item has one of these values.
 *
 * @param falseValue what SET ... TO FALSE puts into the item
 */
private[frontend] final case class ConditionName(
    name: String,
    item: DataReference,
    values: List[ValueRange],
    falseValue: Option[LiteralValue],
)

/** What WORKING-STORAGE declares. */
private[frontend] final case class Declarations(items: List[DataItem], conditionNames: List[ConditionName])
