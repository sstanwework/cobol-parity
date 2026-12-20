package cobolparity.frontend

/**
 * Statements inside of another one.
 *
 * @param name  what stands in front of them, for diagnostics
 * @param owner the statements or phrases that can be nested
 */
private[frontend] enum Body(val name: String, val owner: String):
  case SizeError extends Body("SIZE ERROR phrase", "SIZE ERROR phrases")
  case If extends Body("IF", "IF statements")
  case Else extends Body("ELSE", "IF statements")
  case When extends Body("WHEN", "EVALUATE statements")
  case WhenOther extends Body("WHEN OTHER", "EVALUATE statements")
  case Perform extends Body("inline PERFORM", "inline PERFORM statements")
