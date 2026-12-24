      * A redefinition at level 01 that is larger than the item it
      * redefines. Behind the original the record holds binary zeros,
      * and the rules for bytes that are not digits apply to them.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-REDEFINES-LARGER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(2) VALUE "12".
       01  B REDEFINES A PIC X(5).
       01  N REDEFINES A PIC 9(4).
       01  S REDEFINES A PIC S9(4).
       01  F REDEFINES A PIC 9(2)V99.
       01  C PIC X(5).
       01  M PIC 9(4).
       01  T PIC 9(5) VALUE 1.
       PROCEDURE DIVISION.
           DISPLAY "[" B "] [" N "] [" F "]".
           IF B < "12" DISPLAY "B < '12'" END-IF.
           IF B < "12   " DISPLAY "B < '12   '" END-IF.
           IF B NUMERIC DISPLAY "B NUMERIC" END-IF.
           IF B ALPHABETIC DISPLAY "B ALPHABETIC" END-IF.
           IF N NUMERIC DISPLAY "N NUMERIC" END-IF.
           IF N = 12 DISPLAY "N = 12" END-IF.
           IF N = 1200 DISPLAY "N = 1200" END-IF.
           MOVE B TO C.
           IF C = B DISPLAY "C = B" END-IF.
           MOVE N TO M.
           DISPLAY "[" M "]".
           ADD N TO T.
           DISPLAY "[" T "]".
           DISPLAY "[" S "] [" B "]".
           STOP RUN.
