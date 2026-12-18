      * The continuation of a literal can open in column 71. Only one
      * character then fits behind the delimiter.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M2-COLUMN-71.
       PROCEDURE DIVISION.
           DISPLAY                                             "ABCDEFGH
      -                                                               "I
      -                                                               "J
      -    "K".
           STOP RUN.
