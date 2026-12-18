      * The digits of a whole number start at the left, as written,
      * without the sign.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-LITERAL-9-X.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  R1 PIC X(2).
       01  R2 PIC X(5).
       01  R3 PIC X(40).
       PROCEDURE DIVISION.
           MOVE 5 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE -5 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE +5 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE 007 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE 1234567 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE -00 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE 12345678901234567890123456789012345678 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           STOP RUN.
