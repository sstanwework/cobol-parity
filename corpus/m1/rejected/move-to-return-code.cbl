      * Special registers are outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-RETURN-CODE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 3.
       PROCEDURE DIVISION.
           MOVE A TO RETURN-CODE.
           MOVE 0 TO RETURN-CODE.
           STOP RUN.
