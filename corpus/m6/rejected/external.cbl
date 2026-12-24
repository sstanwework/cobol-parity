      * EXTERNAL is outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-EXTERNAL.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G EXTERNAL.
           05  A PIC X.
       PROCEDURE DIVISION.
           DISPLAY "[" G "]".
           STOP RUN.
