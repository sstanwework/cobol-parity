      * INITIALIZE without a phrase. Text gets spaces, numbers get
      * zeros, and a part of an item gets spaces. In a group it leaves
      * out elementary FILLER items and every redefinition below the
      * item, but not an item it names itself. The subscripts of an
      * operand are read when its turn comes.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-INITIALIZE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  A PIC X(2) VALUE "AB".
           05  N PIC S9(2)V9 VALUE -1.5.
           05  FILLER PIC X(2) VALUE "FF".
           05  F7 PIC 9 VALUE 7.
           05  R REDEFINES F7 PIC X.
           05  T OCCURS 2.
               10  TA PIC X VALUE "Q".
               10  TN PIC 9 VALUE 5.
           05  H.
               10  HA PIC X VALUE "H".
               10  HB REDEFINES HA PIC 9.
       01  GR REDEFINES G.
           05  GRA PIC 9(3).
       01  X PIC X(3) VALUE "XYZ".
       01  Y PIC 9(3) VALUE 123.
       01  I PIC 9 VALUE 2.
       PROCEDURE DIVISION.
           DISPLAY "[" G "]".
           INITIALIZE G.
           DISPLAY "[" G "]".
           MOVE "*************" TO G.
           INITIALIZE T(I) X Y.
           DISPLAY "[" G "][" X "][" Y "]".
           MOVE "*************" TO G.
           INITIALIZE GR.
           DISPLAY "[" G "]".
           MOVE "*************" TO G.
           INITIALIZE H.
           DISPLAY "[" G "]".
           MOVE "*************" TO G.
           INITIALIZE HB.
           DISPLAY "[" G "]".
           MOVE "*************" TO G.
           INITIALIZE TN(1) A G(I:3).
           DISPLAY "[" G "]".
           MOVE 1 TO I.
           MOVE "*************" TO G.
           INITIALIZE I T(I + 1).
           DISPLAY "[" G "] " I.
           STOP RUN.
