      * A signed item that holds no number. A last byte that can be
      * no digit moves as zero, except between equal pictures.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-BAD-S9.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  S1 PIC S9(3) VALUE "1 2".
       01  S2 PIC S9(3) VALUE "12 ".
       01  S3 PIC S9(3) VALUE "12A".
       01  S4 PIC S9(3) VALUE "ABC".
       01  S5 PIC S9(3) VALUE "1Bs".
       01  S6 PIC S9(3) VALUE "  p".
       01  S7 PIC S9(3) VALUE "-12".
       01  S8 PIC S9(3) VALUE "12}".
       01  R1 PIC S9(3).
       01  R2 PIC S9(2).
       01  R3 PIC S9(5).
       01  R4 PIC S9(3)V99.
       01  R5 PIC 9(3).
       01  R6 PIC 9(5).
       01  R7 PIC X(3).
       01  R8 PIC X(5).
       PROCEDURE DIVISION.
           MOVE S1 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE S2 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE S3 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE S4 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE S5 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE S6 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE S7 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE S8 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           STOP RUN.
