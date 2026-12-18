      * ALL literals are outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-ALL.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(3).
       PROCEDURE DIVISION.
           MOVE ALL "AB" TO A.
           DISPLAY A.
           STOP RUN.
