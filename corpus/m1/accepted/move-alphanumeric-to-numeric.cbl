      * Digits in an alphanumeric item move as a whole number: they
      * end up at the right, before the decimal point.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-X-TO-9.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  S1 PIC X(5) VALUE "12345".
       01  S2 PIC X(5) VALUE "00042".
       01  S3 PIC X(5) VALUE "00000".
       01  R1 PIC 9(5).
       01  R2 PIC 9(3).
       01  R3 PIC 9(7).
       01  R4 PIC 9(3)V99.
       01  R5 PIC S9(5).
       01  R6 PIC SV99.
       PROCEDURE DIVISION.
           MOVE S1 TO R1 R2 R3 R4 R5 R6.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]".
           MOVE S2 TO R1 R2 R3 R4 R5 R6.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]".
           MOVE S3 TO R1 R2 R3 R4 R5 R6.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]".
           STOP RUN.
