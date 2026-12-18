      * The digits move without the sign, also when the number is
      * negative.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-S9-TO-X.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  S1 PIC S9(3) VALUE 123.
       01  S2 PIC S9(3) VALUE -123.
       01  S3 PIC S9(3) VALUE -7.
       01  S4 PIC S9(3) VALUE 0.
       01  R1 PIC X(2).
       01  R2 PIC X(3).
       01  R3 PIC X(5).
       PROCEDURE DIVISION.
           MOVE S1 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE S2 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE S3 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE S4 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           STOP RUN.
