      * Numbers are lined up at the decimal point. High-order digits
      * that do not fit are lost, without a message.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-9-TO-9.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  S1 PIC 9(3) VALUE 123.
       01  S2 PIC 9(3) VALUE 7.
       01  S3 PIC 9(3) VALUE 0.
       01  R1 PIC 9(3).
       01  R2 PIC 9(2).
       01  R3 PIC 9(5).
       01  R4 PIC 9(3)V99.
       01  R5 PIC 9V9.
       01  R6 PIC V99.
       01  R7 PIC S9(3).
       01  R8 PIC S9(5).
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
           STOP RUN.
