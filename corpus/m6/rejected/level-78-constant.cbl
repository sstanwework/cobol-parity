      * Named constants are outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-LEVEL-78-CONSTANT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       78  K VALUE "AB".
       01  A PIC X(2) VALUE K.
       PROCEDURE DIVISION.
           DISPLAY A.
           STOP RUN.
