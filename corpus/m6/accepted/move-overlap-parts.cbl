      * A MOVE between parts of text that share bytes gives what a copy
      * of the sender would give, in both directions. A number moved to
      * itself through the same subscript keeps its bytes.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-MOVE-OVERLAP-PARTS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  R PIC X(8) VALUE "ABCDEFGH".
       01  G.
           05  T PIC S9(2) OCCURS 3 VALUE -7.
       01  I PIC 9 VALUE 2.
       01  J PIC 9 VALUE 2.
       PROCEDURE DIVISION.
           MOVE R(1:5) TO R(3:6).
           DISPLAY "[" R "]".
           MOVE R(4:5) TO R(1:4).
           DISPLAY "[" R "]".
           MOVE R(I:4) TO R(J + 1:4).
           DISPLAY "[" R "]".
           MOVE R(J + 2:4) TO R(I:5).
           DISPLAY "[" R "]".
           MOVE T(I) TO T(J).
           DISPLAY G.
           MOVE R TO R.
           DISPLAY "[" R "]".
           STOP RUN.
