      * A literal of nothing but spaces fills any item with spaces,
      * a numeric one included. MOVE SPACE to a numeric item does
      * not compile.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-BLANK-LITERAL.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  R1 PIC X(3).
       01  R2 PIC 9(3).
       01  R3 PIC S9(3).
       01  R4 PIC 9(3)V99.
       01  R5 PIC SV9.
       PROCEDURE DIVISION.
           MOVE " " TO R1 R2 R3 R4 R5.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]".
           MOVE "     " TO R1 R2 R3 R4 R5.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]".
           MOVE "" TO R1 R2 R3 R4 R5.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]".
           STOP RUN.
