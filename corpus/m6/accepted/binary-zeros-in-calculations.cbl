      * Arithmetic reads a number whose first byte is a binary zero as
      * minus ten to the power of its length, at its own scale, and
      * does not read its sign, so the last byte is not repaired.
      * ADD and SUBTRACT of a single small whole item take a shortcut
      * that reads each byte as its distance from 0 instead, and that
      * repairs the sign. A comparison of whole items reads them byte
      * by byte as well; decimal places or 20 digits make it read them
      * as arithmetic does.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-BINARY-ZEROS-IN-CALCULATIONS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(2) VALUE "AB".
       01  R REDEFINES A.
           05  FILLER PIC X(2).
           05  S1 PIC S9(4).
           05  S2 PIC S9(4).
           05  S3 PIC S9(4).
           05  S4 PIC S9(4).
           05  S5 PIC S9(4).
           05  S6 PIC S9(4).
           05  U1 PIC 9(4).
           05  U2 PIC 9(4).
           05  D1 PIC S9(2)V99.
           05  L1 PIC S9(20).
       01  W PIC S9(9).
       01  K PIC S9(9)V99 VALUE -100.
       PROCEDURE DIVISION.
           COMPUTE W = S1.
           DISPLAY "COMPUTE " W.
           MOVE 7 TO W.
           ADD S2 TO W.
           DISPLAY "ADD " W.
           MOVE 7 TO W.
           ADD S3 TO W ROUNDED.
           DISPLAY "ADD ROUNDED " W.
           MULTIPLY S4 BY 2 GIVING W.
           DISPLAY "MULTIPLY " W.
           ADD 1 TO S5.
           DISPLAY "ADD TO " S5.
           IF S6 < 0 DISPLAY "BELOW 0" ELSE DISPLAY "NOT BELOW 0".
           IF S6 + 0 = -10000 DISPLAY "CALCULATED" ELSE DISPLAY "NO".
           ADD 1 TO U1.
           DISPLAY "UNSIGNED " U1.
           MOVE "9" TO U2(4:1).
           COMPUTE W = U2 + 0.
           DISPLAY "FIRST BYTE " W.
           IF D1 = K DISPLAY "D1 = K" ELSE DISPLAY "D1 NOT = K".
           IF L1 < 0 DISPLAY "L1 < 0" ELSE DISPLAY "L1 NOT < 0".
           DISPLAY "[" R "]".
           STOP RUN.
