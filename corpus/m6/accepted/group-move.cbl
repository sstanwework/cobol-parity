      * A MOVE to or from a group copies bytes and converts nothing.
      * A number goes in as it is stored, a literal as its digits.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-GROUP-MOVE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  GA PIC X(2) VALUE "12".
           05  GN PIC 9(3) VALUE 3.
       01  H.
           05  HN PIC S9(3) VALUE -45.
       01  N5 PIC 9(5).
       01  S5 PIC S9(5) VALUE -7.
       01  X7 PIC X(7).
       01  F PIC 9(3)V99 VALUE 12.5.
       01  W.
           05  W1 PIC X.
       PROCEDURE DIVISION.
           MOVE S5 TO G.
           DISPLAY "[" G "]".
           MOVE F TO G.
           DISPLAY "[" G "]".
           MOVE "AB" TO G.
           DISPLAY "[" G "]".
           MOVE 42 TO G.
           DISPLAY "[" G "]".
           MOVE -4 TO G.
           DISPLAY "[" G "]".
           MOVE ZERO TO G.
           DISPLAY "[" G "]".
           MOVE SPACES TO G.
           DISPLAY "[" G "]".
           MOVE H TO G.
           DISPLAY "[" G "]".
           MOVE "12345" TO G.
           MOVE G TO N5 S5 F X7.
           DISPLAY N5 " " S5 " " F " [" X7 "]".
           MOVE "12" TO G.
           MOVE G TO N5 S5 F.
           DISPLAY "[" N5 "] [" S5 "] [" F "]".
           MOVE G TO W.
           MOVE W TO G.
           DISPLAY "[" W "] [" G "]".
           STOP RUN.
