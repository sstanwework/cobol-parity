      * The item, its start and its step can have decimal places. Those
      * that the item does not have are cut off at each step.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-VARYING-DECIMALS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  I PIC 9V9.
       01  K PIC 9V99.
       PROCEDURE DIVISION.
           PERFORM P-1 VARYING I FROM 1 BY .25 UNTIL I > 1.5.
           DISPLAY "BACK " I.
           PERFORM P-2 VARYING K FROM 1 BY .25 UNTIL K > 1.5.
           DISPLAY "BACK " K.
           STOP RUN.
       P-1.
           DISPLAY "P-1 " I.
       P-2.
           DISPLAY "P-2 " K.
