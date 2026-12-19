      * When only zeros of a negative result fit, the minus sign stays
      * in storage. DISPLAY shows a plus. A result that is cut to zero
      * has no sign.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-NEGATIVE-ZERO.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(2) VALUE -99.
       01  B PIC S9(2) VALUE -99.
       01  C PIC S9(2).
       01  D PIC S9(2) VALUE -1.
       01  T PIC X(2).
       PROCEDURE DIVISION.
           SUBTRACT 1 FROM A.
           SUBTRACT 1.0 FROM B.
           ADD -0.9 GIVING C.
           ADD 1 TO D.
           DISPLAY A B C D.
           MOVE A TO T.
           DISPLAY T.
           STOP RUN.
