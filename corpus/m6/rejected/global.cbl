      * GLOBAL is outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-GLOBAL.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G GLOBAL.
           05  A PIC X VALUE "A".
       PROCEDURE DIVISION.
           DISPLAY G.
           STOP RUN.
