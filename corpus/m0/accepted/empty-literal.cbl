      * A literal with nothing between its delimiters is one space,
      * with either delimiter and also when it is continued.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M0-EMPTY-LITERAL.
       PROCEDURE DIVISION.
           DISPLAY "".
           DISPLAY ''.
           DISPLAY "[" "" "]".
           DISPLAY '' '''' ''.
           DISPLAY "" NO ADVANCING.
           DISPLAY "|".
           DISPLAY                                                     "
      -    "".
           DISPLAY "|".
           STOP RUN.
