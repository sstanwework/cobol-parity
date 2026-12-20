      * With TEST AFTER there is always a first pass.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-UNTIL-TEST-AFTER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 9 VALUE 0.
       PROCEDURE DIVISION.
           PERFORM P-1 TEST AFTER UNTIL N > 2.
           DISPLAY "BACK " N.
           PERFORM P-1 WITH TEST AFTER UNTIL N > 2.
           DISPLAY "BACK " N.
           STOP RUN.
       P-1.
           ADD 1 TO N.
           DISPLAY "P-1 " N.
