      * An alphanumeric item is displayed at its full length, trailing
      * spaces included.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-DISPLAY-ALPHANUMERIC.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(8) VALUE "AB".
       01  B PIC X VALUE "C".
       PROCEDURE DIVISION.
           DISPLAY A.
           DISPLAY A B.
           DISPLAY B A.
           DISPLAY A NO ADVANCING.
           DISPLAY "|".
           STOP RUN.
