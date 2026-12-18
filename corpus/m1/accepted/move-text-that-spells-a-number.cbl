      * Text is read as a number: spaces around and inside it, a sign
      * in front, a decimal point and commas are all understood.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-SPELLED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  S1 PIC X(6) VALUE "12".
       01  S2 PIC X(6) VALUE "  12".
       01  S3 PIC X(6) VALUE "1 2".
       01  S4 PIC X(6) VALUE "-12".
       01  S5 PIC X(6) VALUE "+12".
       01  S6 PIC X(6) VALUE "- 12".
       01  S7 PIC X(6) VALUE " -1.5".
       01  S8 PIC X(6) VALUE ".5".
       01  S9 PIC X(6) VALUE "12.345".
       01  S10 PIC X(6) VALUE "1,234".
       01  S11 PIC X(6) VALUE "-0".
       01  S12 PIC X(6) VALUE "".
       01  R1 PIC 9(4).
       01  R2 PIC S9(4).
       01  R3 PIC S9(4)V99.
       01  R4 PIC S9V9.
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
           MOVE S8 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE S9 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE S10 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE S11 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           MOVE S12 TO R1 R2 R3 R4.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]".
           STOP RUN.
