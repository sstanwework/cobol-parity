      * GnuCOBOL takes OR between the values, although no standard has
      * it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-CONDITION-NAME-OR.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 2.
           88  N VALUE 1 OR 2.
       PROCEDURE DIVISION.
           IF N DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           STOP RUN.
