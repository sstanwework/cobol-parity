      * SPACE and ZERO are the only figurative constants in the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-QUOTE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(3).
       PROCEDURE DIVISION.
           MOVE QUOTE TO A.
           DISPLAY A.
           STOP RUN.
