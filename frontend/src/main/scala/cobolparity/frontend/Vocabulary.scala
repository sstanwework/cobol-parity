package cobolparity.frontend

import cobolparity.ir.FigurativeConstant

/**
 * Words the parser recognises in order to name what it rejects. These lists only shape
 * diagnostics: every word outside the subset is rejected whether it is listed or not. The exception is
 * `reserved`, which decides what can be a program name.
 */
private[frontend] object Vocabulary:
  val divisions: Set[String] = Set("IDENTIFICATION", "ID", "ENVIRONMENT", "DATA", "PROCEDURE")

  val identificationParagraphs: Set[String] =
    Set("AUTHOR", "INSTALLATION", "DATE-WRITTEN", "DATE-COMPILED", "SECURITY", "REMARKS")

  val figurativeConstants: Set[String] = Set(
    "SPACE", "SPACES", "ZERO", "ZEROS", "ZEROES", "QUOTE", "QUOTES",
    "HIGH-VALUE", "HIGH-VALUES", "LOW-VALUE", "LOW-VALUES", "NULL", "NULLS", "ALL",
  )

  /** The figurative constant a word stands for, if the subset has it. */
  def supportedFigurative(upper: String): Option[FigurativeConstant] = upper match
    case "SPACE" | "SPACES"           => Some(FigurativeConstant.SPACE)
    case "ZERO" | "ZEROS" | "ZEROES"  => Some(FigurativeConstant.ZERO)
    case _                            => None

  val verbs: Set[String] = Set(
    "ACCEPT", "ADD", "ALLOCATE", "ALTER", "CALL", "CANCEL", "CLOSE", "COMMIT", "COMPUTE",
    "CONTINUE", "COPY", "DELETE", "DISPLAY", "DIVIDE", "EJECT", "ENTRY", "EVALUATE", "EXHIBIT",
    "EXIT", "FREE", "GENERATE", "GO", "GOBACK", "IF", "INITIALIZE", "INITIATE", "INSPECT",
    "INVOKE", "JSON", "MERGE", "MOVE", "MULTIPLY", "OPEN", "PERFORM", "RAISE", "READ",
    "RECEIVE", "RELEASE", "REPLACE", "RESUME", "RETURN", "REWRITE", "ROLLBACK", "SEARCH",
    "SEND", "SET", "SORT", "START", "STOP", "STRING", "SUBTRACT", "SUPPRESS", "TERMINATE",
    "TRANSFORM", "UNLOCK", "UNSTRING", "USE", "VALIDATE", "WRITE", "XML",
  )

  /** Words that may follow DISPLAY's operands but belong to forms outside the subset. */
  val displayClauses: Map[String, String] = Map(
    "UPON" -> "DISPLAY UPON",
    "ON" -> "DISPLAY ON EXCEPTION",
    "EXCEPTION" -> "DISPLAY ON EXCEPTION",
    "NOT" -> "DISPLAY NOT ON EXCEPTION",
    "END-DISPLAY" -> "END-DISPLAY",
    "AT" -> "screen DISPLAY (AT, LINE, COLUMN)",
    "LINE" -> "screen DISPLAY (AT, LINE, COLUMN)",
    "COLUMN" -> "screen DISPLAY (AT, LINE, COLUMN)",
    "COL" -> "screen DISPLAY (AT, LINE, COLUMN)",
  )

  /** Words that cannot be used as a program name. */
  val reserved: Set[String] =
    divisions ++ identificationParagraphs ++ figurativeConstants ++ verbs ++ displayClauses.keySet ++
      Set("PROGRAM-ID", "DIVISION", "SECTION", "RUN", "WITH", "NO", "ADVANCING", "END", "PROGRAM") ++
      // Refused by GnuCOBOL as a program name, in any spelling.
      Set("END-OF-PAGE", "EOP", "FUNCTION", "INVALID", "OVERFLOW", "PIC", "PICTURE", "PROCESS", "WHEN")
