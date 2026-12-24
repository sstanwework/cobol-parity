      * While GnuCOBOL compares a number with a text, the sign is out
      * of the last byte of the number in storage, and a bad sign has
      * become 0. A text that holds that byte, as a part of the number,
      * a group around it or a redefinition does, holds the digit then,
      * on either side of the comparison. Afterwards the sign is back.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-COMPARE-WITH-OWN-SIGN.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9 VALUE -5.
       01  G.
           05  N PIC S9 VALUE -5.
       01  R PIC S99 VALUE -12.
       01  B REDEFINES R PIC XX.
       01  P PIC S99 VALUE 12.
       01  C PIC S99 VALUE 0.
       PROCEDURE DIVISION.
           IF A(1:1) = A DISPLAY "PART EQUAL" ELSE DISPLAY "PART NOT".
           IF A = A(1:1) DISPLAY "PART EQUAL" ELSE DISPLAY "PART NOT".
           IF G = N DISPLAY "GROUP EQUAL" ELSE DISPLAY "GROUP NOT".
           IF B = R DISPLAY "REDEF EQUAL" ELSE DISPLAY "REDEF NOT".
           IF P(2:1) = P DISPLAY "PLUS EQUAL" ELSE DISPLAY "PLUS NOT".
           EVALUATE G WHEN N DISPLAY "EVAL EQUAL"
               WHEN OTHER DISPLAY "EVAL NOT" END-EVALUATE.
           MOVE "1A" TO C(1:2).
           IF C(1:2) = C DISPLAY "BAD EQUAL" ELSE DISPLAY "BAD NOT".
           DISPLAY A " " G " " R " " B " " C(1:2).
           STOP RUN.
