      * In a table, INITIALIZE sets the first occurrence and copies it
      * over the others, so the bytes of each FILLER item in the table
      * become those of the first occurrence. A table in which nothing
      * is set keeps its bytes. An element is set on its own.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-INITIALIZE-TABLE-WITH-FILLER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A.
           05  B OCCURS 4.
               10  C PIC X.
               10  FILLER PIC 9.
       01  N.
           05  O OCCURS 2.
               10  P OCCURS 2.
                   15  Q PIC X.
                   15  FILLER PIC X.
               10  FILLER PIC X.
       01  G.
           05  H OCCURS 2.
               10  I PIC X.
               10  J OCCURS 2.
                   15  FILLER PIC X.
               10  FILLER PIC X.
       PROCEDURE DIVISION.
           MOVE "a1b2c3d4" TO A.
           INITIALIZE A.
           DISPLAY "[" A "]".
           MOVE "abcdefghij" TO N.
           INITIALIZE N.
           DISPLAY "[" N "]".
           MOVE "abcdefghij" TO N.
           INITIALIZE O(2).
           DISPLAY "[" N "]".
           MOVE "abcdefgh" TO G.
           INITIALIZE G.
           DISPLAY "[" G "]".
           MOVE "a1b2c3d4" TO A.
           INITIALIZE B(3).
           DISPLAY "[" A "]".
           STOP RUN.
