      * Commas between receivers are outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-COMMA.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(3).
       01  B PIC X(3).
       PROCEDURE DIVISION.
           MOVE "AB" TO A, B.
           DISPLAY A B.
           STOP RUN.
