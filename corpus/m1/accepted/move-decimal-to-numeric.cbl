      * Decimal places that do not fit are cut off, not rounded.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-V-TO-9.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  S1 PIC 9(2)V99 VALUE 12.34.
       01  S2 PIC 9(2)V99 VALUE 0.05.
       01  S3 PIC 9(2)V99 VALUE 99.99.
       01  S4 PIC 9(2)V99 VALUE 0.
       01  R1 PIC 9(2).
       01  R2 PIC 9.
       01  R3 PIC 9(4).
       01  R4 PIC 9(2)V9.
       01  R5 PIC 9(2)V99.
       01  R6 PIC 9(3)V9(3).
       01  R7 PIC V9.
       01  R8 PIC V9(4).
       01  R9 PIC S9(2)V99.
       PROCEDURE DIVISION.
           MOVE S1 TO R1 R2 R3 R4 R5 R6 R7 R8 R9.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]"
                    "[" R9 "]".
           MOVE S2 TO R1 R2 R3 R4 R5 R6 R7 R8 R9.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]"
                    "[" R9 "]".
           MOVE S3 TO R1 R2 R3 R4 R5 R6 R7 R8 R9.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]"
                    "[" R9 "]".
           MOVE S4 TO R1 R2 R3 R4 R5 R6 R7 R8 R9.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]"
                    "[" R9 "]".
           STOP RUN.
