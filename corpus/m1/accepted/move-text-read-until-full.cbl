      * Reading stops when the receiver is full, so what follows the
      * last digit it needs does not matter. A receiver with decimal
      * places reads on and finds it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-UNTIL-FULL.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  S1 PIC X(6) VALUE "12A".
       01  S2 PIC X(6) VALUE "12-".
       01  S3 PIC X(6) VALUE "1.2.3".
       01  S4 PIC X(6) VALUE "12.3A".
       01  S5 PIC X(6) VALUE "12.345".
       01  S6 PIC X(6) VALUE "A1234".
       01  S7 PIC X(6) VALUE "1A2345".
       01  R1 PIC 9(2).
       01  R2 PIC 9(4).
       01  R3 PIC 9(4)V99.
       01  R4 PIC S9(2)V9.
       PROCEDURE DIVISION.
           MOVE S1 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE S2 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE S3 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE S4 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE S5 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE S6 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE S7 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           STOP RUN.
