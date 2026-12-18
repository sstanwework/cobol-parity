      * The same text gives different results from a literal and from
      * an item.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-LITERAL-OR-ITEM.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  T1 PIC X(3) VALUE "ABC".
       01  T2 PIC X(3) VALUE "-12".
       01  T3 PIC X(3) VALUE "1.5".
       01  T4 PIC X(3) VALUE "   ".
       01  R PIC 9(5).
       01  S PIC S9(5).
       PROCEDURE DIVISION.
           MOVE "ABC" TO R S.
           DISPLAY "[" R "][" S "]".
           MOVE T1 TO R S.
           DISPLAY "[" R "][" S "]".
           MOVE "-12" TO R S.
           DISPLAY "[" R "][" S "]".
           MOVE T2 TO R S.
           DISPLAY "[" R "][" S "]".
           MOVE "1.5" TO R S.
           DISPLAY "[" R "][" S "]".
           MOVE T3 TO R S.
           DISPLAY "[" R "][" S "]".
           MOVE "   " TO R S.
           DISPLAY "[" R "][" S "]".
           MOVE T4 TO R S.
           DISPLAY "[" R "][" S "]".
           STOP RUN.
