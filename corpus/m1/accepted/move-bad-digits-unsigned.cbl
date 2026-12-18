      * An unsigned item that holds no number. Between equal pictures
      * the bytes are copied as they are. Otherwise a space becomes
      * zero, and every other byte moves unchanged.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-BAD-9.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  S1 PIC 9(3) VALUE "1 2".
       01  S2 PIC 9(3) VALUE "AB ".
       01  S3 PIC 9(3) VALUE "   ".
       01  S4 PIC 9(3) VALUE "-12".
       01  S5 PIC 9(3) VALUE "1.5".
       01  S6 PIC 9(3) VALUE "12s".
       01  S7 PIC 9(3) VALUE "1B2".
       01  R1 PIC 9(3).
       01  R2 PIC 9(2).
       01  R3 PIC 9(5).
       01  R4 PIC 9(3)V99.
       01  R5 PIC S9(3).
       01  R6 PIC S9(5).
       01  R7 PIC X(3).
       01  R8 PIC X(5).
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
           MOVE S4 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE S5 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE S6 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           MOVE S7 TO R1 R2 R3 R4 R5 R6 R7 R8.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]" "[" R4 "]"
                    "[" R5 "]" "[" R6 "]" "[" R7 "]" "[" R8 "]".
           STOP RUN.
