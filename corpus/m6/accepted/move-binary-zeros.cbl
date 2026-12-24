      * A redefinition larger than its item ends in binary zeros.
      * Between numeric items of different pictures such a byte moves
      * as 0, like a space. Between equal pictures it is copied, and a
      * MOVE to text copies it too.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-MOVE-BINARY-ZEROS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(2) VALUE "12".
       01  N REDEFINES A PIC 9(5).
       01  B PIC X(2) VALUE "AB".
       01  M REDEFINES B PIC 9(4).
       01  R1 PIC 9(6).
       01  R2 PIC 9(3).
       01  R3 PIC S9(6).
       01  R4 PIC 9(5)V9.
       01  R5 PIC 9(5).
       01  R6 PIC X(5).
       01  R7 PIC 9(6).
       01  R8 PIC 9(2)V99.
       PROCEDURE DIVISION.
           MOVE N TO R1 R2 R3 R4 R5 R6.
           MOVE M TO R7 R8.
           DISPLAY R1 " " R2 " " R3 " " R4 " " R7 " " R8.
           IF R5 = N DISPLAY "SAME" ELSE DISPLAY "OTHER".
           DISPLAY "[" R6 "]".
           STOP RUN.
