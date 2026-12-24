      * MOVE -0 stores a negative zero when the literal has fewer
      * decimal places than the item, and plain zeros when it has as
      * many. Both show as +0; the group around shows the difference.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-STORED-NEGATIVE-ZERO.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  A PIC S9(3).
           05  B PIC S9(2)V9.
           05  C PIC S9(2)V9.
       PROCEDURE DIVISION.
           MOVE -0 TO A.
           MOVE -0 TO B.
           MOVE -0.0 TO C.
           DISPLAY A " " B " " C.
           DISPLAY "[" G "]".
           IF A = ZERO AND B = 0 DISPLAY "ZERO" END-IF.
           IF A NEGATIVE DISPLAY "NEGATIVE" END-IF.
           MOVE A TO C.
           DISPLAY "[" G "]".
           STOP RUN.
