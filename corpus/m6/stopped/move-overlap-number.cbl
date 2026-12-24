      * A MOVE of a number to bytes it shares with itself, at a place
      * that only the run finds. GnuCOBOL clears the receiver before
      * it reads the sender, so the result depends on the order of its
      * steps. The run stops before the MOVE.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-MOVE-OVERLAP-NUMBER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  X PIC X(6) VALUE "123456".
       01  N REDEFINES X PIC 9(4).
       01  I PIC 9 VALUE 5.
       PROCEDURE DIVISION.
           MOVE N TO X(I:2).
           DISPLAY X.
           MOVE 2 TO I.
           MOVE N TO X(I:4).
           DISPLAY X.
           STOP RUN.
