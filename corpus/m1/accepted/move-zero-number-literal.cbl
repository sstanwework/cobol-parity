      * Zero literals, and negative literals of which only zeros fit.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-LITERAL-0.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  R1 PIC 9(2).
       01  R2 PIC S9(2).
       01  R3 PIC S9(3)V99.
       01  R4 PIC SV9.
       PROCEDURE DIVISION.
           MOVE 0 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE -0 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE -0.0 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE -0.00 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE -100 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE -1.00 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE -0.001 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           STOP RUN.
