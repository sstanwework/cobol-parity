      * An unsigned receiver gets the digits without the sign.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-S9-TO-9.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  S1 PIC S9(3) VALUE 123.
       01  S2 PIC S9(3) VALUE -123.
       01  S3 PIC S9(3) VALUE -7.
       01  S4 PIC S9(3) VALUE 0.
       01  R1 PIC 9(3).
       01  R2 PIC 9(2).
       01  R3 PIC 9(5).
       01  R4 PIC 9(3)V99.
       PROCEDURE DIVISION.
           MOVE S1 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE S2 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE S3 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE S4 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           STOP RUN.
