      * ALL literals are outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-VALUE-ALL.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(3) VALUE ALL "AB".
       PROCEDURE DIVISION.
           DISPLAY A.
           STOP RUN.
