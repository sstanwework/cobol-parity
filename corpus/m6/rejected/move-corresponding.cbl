      * MOVE CORRESPONDING is outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-MOVE-CORRESPONDING.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  A PIC X VALUE "A".
       01  H.
           05  A PIC X.
       PROCEDURE DIVISION.
           MOVE CORRESPONDING G TO H.
           DISPLAY H.
           STOP RUN.
