      * ROUNDED without MODE rounds exact halves away from zero. The
      * other modes are not in the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-ROUNDED-MODE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3) VALUE 1.
       PROCEDURE DIVISION.
           ADD 1.5 TO A ROUNDED MODE IS NEAREST-EVEN.
           DISPLAY A.
           STOP RUN.
