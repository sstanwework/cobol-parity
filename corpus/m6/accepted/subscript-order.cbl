      * Subscripts are read from the last to the first, and the start
      * of a reference modification after them. S and U share one byte
      * that holds "A". Read as the signed S, the byte is repaired to
      * "0", so S is 0, and U then reads "0" as 0 too. Read first, U
      * counts "A" as its distance from "0", 17.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-SUBSCRIPT-ORDER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  R.
           05  F    PIC X(40).
           05  ROW  OCCURS 20.
               10  CELL PIC X OCCURS 20.
       01  P.
           05  G    PIC X(10).
           05  T    PIC X(2) OCCURS 20.
       01  K.
           05  S    PIC S9.
           05  U    REDEFINES S PIC 9.
           05  X    REDEFINES S PIC X.
       PROCEDURE DIVISION.
           MOVE SPACE TO R P.
           MOVE "P" TO R(20:1).
           MOVE "Q" TO R(360:1).
           MOVE "M" TO P(42:1).
           MOVE "N" TO P(8:1).
      * S is read first: CELL(0 0), a byte of F.
           MOVE "A" TO X.
           DISPLAY "[" CELL(U S) "]" X.
      * U is read first: CELL(0 17).
           MOVE "A" TO X.
           DISPLAY "[" CELL(S U) "]" X.
      * The subscript U is read before the start S: T(17)(0:1).
           MOVE "A" TO X.
           DISPLAY "[" T(U)(S:1) "]" X.
           STOP RUN.
