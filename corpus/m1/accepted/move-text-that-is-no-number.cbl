      * Text that is not a number moves as zero, without a sign.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-NO-NUMBER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  S1 PIC X(6) VALUE "ABC".
       01  S2 PIC X(6) VALUE "A12".
       01  S3 PIC X(6) VALUE "1A2".
       01  S4 PIC X(6) VALUE "1-2".
       01  S5 PIC X(6) VALUE "--12".
       01  S6 PIC X(6) VALUE "$12".
       01  S7 PIC X(6) VALUE "1/2".
       01  S8 PIC X(6) VALUE "-1A2".
       01  S9 PIC X(6) VALUE "00r".
       01  R1 PIC 9(4).
       01  R2 PIC S9(4).
       01  R3 PIC S9(4)V99.
       PROCEDURE DIVISION.
           MOVE S1 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE S2 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE S3 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE S4 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE S5 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE S6 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE S7 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE S8 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE S9 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           STOP RUN.
