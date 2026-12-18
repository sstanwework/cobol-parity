      * A numeric literal is lined up at the decimal point like
      * an item.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-LITERAL-9.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  R1 PIC 9(2).
       01  R2 PIC 9(5).
       01  R3 PIC 9(3)V99.
       01  R4 PIC S9(2).
       01  R5 PIC S9(5).
       01  R6 PIC S9(3)V99.
       01  R7 PIC V9.
       01  R8 PIC SV9.
       PROCEDURE DIVISION.
           MOVE 5 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE -5 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE +5 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE 007 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE 1.5 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE -1.5 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE .5 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE 1.555 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE 1234567 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE -1234567 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           STOP RUN.
