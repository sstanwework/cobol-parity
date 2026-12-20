      * With TEST AFTER the item does not step behind the last pass, so
      * it keeps the value of that pass.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-VARYING-TEST-AFTER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  I PIC 99.
       PROCEDURE DIVISION.
           PERFORM P-1 TEST AFTER VARYING I FROM 1 BY 1 UNTIL I = 3.
           DISPLAY "BACK " I.
           PERFORM P-1 TEST AFTER VARYING I FROM 7 BY 1 UNTIL I > 3.
           DISPLAY "BACK " I.
           STOP RUN.
       P-1.
           DISPLAY "P-1 " I.
