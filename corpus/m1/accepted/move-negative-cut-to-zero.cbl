      * When only zeros of a negative number fit, the result shows
      * a plus.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-NEGATIVE-CUT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  S1 PIC S9(3)V99 VALUE -100.
       01  S2 PIC S9(3)V99 VALUE -0.05.
       01  S3 PIC S9(3)V99 VALUE -100.05.
       01  R1 PIC S9(2).
       01  R2 PIC SV9.
       01  R3 PIC S9(5)V99.
       01  R4 PIC S9(3).
       PROCEDURE DIVISION.
           MOVE S1 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE S2 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE S3 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           STOP RUN.
