      * A paragraph whose name is a number, and a section whose name is
      * none.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PROCEDURE-NAME-MIXED.
       PROCEDURE DIVISION.
           PERFORM 7 OF S-1.
           STOP RUN.
       S-1 SECTION.
       7.
           DISPLAY "7".
