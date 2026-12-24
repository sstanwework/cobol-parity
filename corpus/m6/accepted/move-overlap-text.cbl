      * A MOVE between items that share bytes, with text on both
      * sides, gives the result of a copy made first. An item moved
      * to itself keeps its bytes, a number too.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-MOVE-OVERLAP-TEXT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  R PIC X(8) VALUE "ABCDEFGH".
       01  R1 REDEFINES R.
           05  A5 PIC X(5).
           05  FILLER PIC X(3).
       01  R2 REDEFINES R.
           05  FILLER PIC X(2).
           05  B6 PIC X(6).
       01  R3 REDEFINES R.
           05  FILLER PIC X(3).
           05  C5 PIC X(5).
       01  R4 REDEFINES R.
           05  D4 PIC X(4).
           05  N4 PIC 9(4).
       PROCEDURE DIVISION.
           MOVE A5 TO B6.
           DISPLAY "[" R "]".
           MOVE C5 TO D4.
           DISPLAY "[" R "]".
           MOVE R TO R1.
           MOVE R2 TO R.
           DISPLAY "[" R "]".
           MOVE "12345678" TO R.
           MOVE N4 TO N4.
           MOVE B6 TO B6.
           DISPLAY "[" R "]".
           STOP RUN.
