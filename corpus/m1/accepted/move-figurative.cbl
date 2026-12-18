      * SPACE and ZERO fill the whole receiver.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-FIGURATIVE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(4) VALUE "ABCD".
       01  N PIC 9(4) VALUE 1234.
       01  S PIC S9(2)V99 VALUE -12.34.
       PROCEDURE DIVISION.
           MOVE ZERO TO A N S.
           DISPLAY "[" A "][" N "][" S "]".
           MOVE SPACE TO A.
           DISPLAY "[" A "]".
           MOVE ZEROS TO A.
           DISPLAY "[" A "]".
           MOVE SPACES TO A.
           DISPLAY "[" A "]".
           MOVE zeroes TO A.
           DISPLAY "[" A "]".
           STOP RUN.
