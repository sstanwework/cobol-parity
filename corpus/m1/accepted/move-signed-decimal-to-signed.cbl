      * A signed number with decimal places. The sign stays when
      * decimal places are cut off.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-S9V-TO-S9.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  S1 PIC S9(2)V99 VALUE 12.34.
       01  S2 PIC S9(2)V99 VALUE -12.34.
       01  S3 PIC S9(2)V99 VALUE -99.99.
       01  R1 PIC S9(2).
       01  R2 PIC S9(2)V9.
       01  R3 PIC S9(2)V99.
       01  R4 PIC S9(3)V9(3).
       01  R5 PIC SV9.
       PROCEDURE DIVISION.
           MOVE S1 TO R1 R2 R3 R4 R5.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]".
           MOVE S2 TO R1 R2 R3 R4 R5.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]".
           MOVE S3 TO R1 R2 R3 R4 R5.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]".
           STOP RUN.
