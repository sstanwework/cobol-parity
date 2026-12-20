      * A condition name takes no storage and changes nothing.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-CONDITION-NAME-UNUSED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X VALUE "Y".
           88  A-IS-YES VALUE "Y".
       PROCEDURE DIVISION.
           DISPLAY A.
           STOP RUN.
