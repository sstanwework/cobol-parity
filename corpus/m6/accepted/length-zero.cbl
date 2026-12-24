      * A part of length 0 compares like a text of no characters,
      * which is padded with spaces: it equals SPACE and "  ", and it
      * is less than "A". It equals ZERO too, it is neither POSITIVE
      * nor NEGATIVE, and it is NUMERIC and ALPHABETIC at once.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-LENGTH-ZERO.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  X PIC X(6) VALUE "AB12CD".
       01  N PIC S9(3) VALUE -12.
       01  L PIC 9 VALUE 0.
       01  Q PIC 9(2) VALUE 7.
       PROCEDURE DIVISION.
           IF X(1:L) = SPACE DISPLAY "a1" ELSE DISPLAY "a0".
           IF X(1:L) = ZERO DISPLAY "b1" ELSE DISPLAY "b0".
           IF X(1:L) = "A" DISPLAY "c1" ELSE DISPLAY "c0".
           IF X(1:L) < "A" DISPLAY "d1" ELSE DISPLAY "d0".
           IF X(1:L) POSITIVE DISPLAY "e1" ELSE DISPLAY "e0".
           IF X(1:L) ZERO DISPLAY "f1" ELSE DISPLAY "f0".
           IF X(1:L) NUMERIC DISPLAY "g1" ELSE DISPLAY "g0".
           IF X(1:L) ALPHABETIC DISPLAY "h1" ELSE DISPLAY "h0".
           IF X(1:L) = X(2:L) DISPLAY "i1" ELSE DISPLAY "i0".
           IF X(1:L) = Q DISPLAY "j1" ELSE DISPLAY "j0".
           IF X(1:L) = N DISPLAY "k1" ELSE DISPLAY "k0".
           IF X(1:L) NEGATIVE DISPLAY "l1" ELSE DISPLAY "l0".
           IF X(1:L) = X DISPLAY "m1" ELSE DISPLAY "m0".
           IF X(1:L) = "  " DISPLAY "n1" ELSE DISPLAY "n0".
           IF X(6:L) = X(1:L) DISPLAY "o1" ELSE DISPLAY "o0".
           MOVE X(1:L) TO Q N.
           DISPLAY "[" X(1:L) "]" Q " " N.
           STOP RUN.
