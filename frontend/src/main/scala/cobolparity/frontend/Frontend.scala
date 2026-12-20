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
    Parser(Lexer(source), foldsLiterals = true).parseProgram()

  /**
   * Like [[compile]], but operations on two literals are left for the run. GnuCOBOL never does this. It is there to
   * find out whether it makes a difference to a program that its compiler works them out.
   */
  @throws[UnsupportedFeatureException]
  def compileWithoutFolding(source: Array[Byte]): Program =
    Parser(Lexer(source), foldsLiterals = false).parseProgram()
