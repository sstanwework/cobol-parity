      * Items and literals of every kind in one DISPLAY.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-DISPLAY-MIXED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(3) VALUE "ab".
       01  N PIC 9(3) VALUE 7.
       01  S PIC S9(3)V9 VALUE -1.5.
       PROCEDURE DIVISION.
           DISPLAY "A=" A ", N=" N ", S=" S ", LITERALS=" 1.50 -2 "z".
           DISPLAY A N S A N S.
           DISPLAY N
                   S
               WITH NO ADVANCING
           DISPLAY A DISPLAY N.
           STOP RUN.
