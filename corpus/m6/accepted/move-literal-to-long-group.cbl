      * A signed numeric literal moved to a group keeps its sign only
      * when the group is at least 16 bytes longer than the digits:
      * -4 gives 4 in a group of 16 bytes and -4 in one of 17. Leading
      * zeros count as digits. A table element counts by its own size,
      * and a part of a group never gets the sign. SET TO TRUE of a
      * condition name on a group moves its literal the same way.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-MOVE-LITERAL-TO-LONG-GROUP.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G16.
           05  FILLER PIC X(16).
       01  G17.
           05  FILLER PIC X(17).
       01  G18.
           05  FILLER PIC X(18).
       01  G20.
           05  G20-A PIC X(4).
           05  G20-B PIC 9(16).
       01  T.
           05  T16 OCCURS 2.
               10  FILLER PIC X(16).
           05  T17 OCCURS 2.
               10  FILLER PIC X(17).
       01  W.
           88  W-MINUS VALUE -4.
           05  FILLER PIC X(20).
       PROCEDURE DIVISION.
           MOVE -4 TO G16 G17.
           DISPLAY "[" G16 "][" G17 "]".
           MOVE +4 TO G16 G17.
           DISPLAY "[" G16 "][" G17 "]".
           MOVE 4 TO G17.
           DISPLAY "[" G17 "]".
           MOVE -12 TO G17 G18.
           DISPLAY "[" G17 "][" G18 "]".
           MOVE -0 TO G18.
           DISPLAY "[" G18 "]".
           MOVE -0004 TO G20.
           DISPLAY "[" G20 "]".
           MOVE -00004 TO G20.
           DISPLAY "[" G20 "]".
           MOVE -4 TO G20(1:18).
           DISPLAY "[" G20 "]".
           MOVE -4 TO T16(2) T17(1).
           DISPLAY "[" T "]".
           IF G17 = -12 DISPLAY "EQUAL" ELSE DISPLAY "OTHER".
           SET W-MINUS TO TRUE.
           DISPLAY "[" W "]".
           IF W-MINUS DISPLAY "MINUS" ELSE DISPLAY "NOT MINUS".
           STOP RUN.
