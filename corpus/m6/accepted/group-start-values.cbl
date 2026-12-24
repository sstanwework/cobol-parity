      * What a group holds when the run starts: the start values of
      * its items, FILLER too, or its own VALUE, padded with spaces.
      * A VALUE in a table is in every occurrence.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-GROUP-START-VALUES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G1.
           05  A PIC X(2).
           05  N PIC 9(3).
           05  FILLER PIC X(2).
           05  FILLER PIC 9(2).
           05  S PIC S9(2)V9.
       01  G3 VALUE "AB".
           05  A PIC X(2).
           05  N PIC 9(3).
       01  G4 VALUE ZERO.
           05  A PIC X(2).
           05  N PIC 9(3).
       01  G5 VALUE SPACE.
           05  A PIC X(2).
           05  N PIC 9(3).
       01  G6.
           05  T OCCURS 3.
               10  TA PIC X VALUE "Q".
               10  TN PIC 9 VALUE 7.
           05  FILLER PIC X(3) VALUE "END".
       01  G7.
           05  H.
               10  HA PIC X.
           05  HN PIC 9(2) VALUE 42.
       01  G8 VALUE "XYZ".
           05  T8 PIC X OCCURS 3.
       01  G9.
           05  U OCCURS 2 VALUE "AB".
               10  U1 PIC X.
               10  U2 PIC X.
           05  V PIC 9 OCCURS 3 TIMES VALUE 4.
       PROCEDURE DIVISION.
           DISPLAY "G1 [" G1 "]".
           DISPLAY "G3 [" G3 "]".
           DISPLAY "G4 [" G4 "]".
           DISPLAY "G5 [" G5 "]".
           DISPLAY "G6 [" G6 "]".
           DISPLAY "G7 [" G7 "] [" H "]".
           DISPLAY "G8 [" G8 "]".
           DISPLAY "G9 [" G9 "]".
           STOP RUN.
