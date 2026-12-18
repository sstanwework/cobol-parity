      * Condition names are outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-CONDITION-NAME.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X VALUE "Y".
           88  A-IS-YES VALUE "Y".
       PROCEDURE DIVISION.
           DISPLAY A.
           STOP RUN.
