package cobolparity.frontend

import cobolparity.ir.Program

/** Compiles fixed-format COBOL source in the supported subset into IR. */
object Frontend:
  /**
   * @param source the program's bytes, exactly as stored on disk
   * @return the program's IR
   * @throws UnsupportedFeatureException at the first construct outside the subset
   */
  @throws[UnsupportedFeatureException]
  def compile(source: Array[Byte]): Program =
    Parser(Lexer(source)).parseProgram()
