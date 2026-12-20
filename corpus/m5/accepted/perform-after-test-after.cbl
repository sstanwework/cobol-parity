      * With TEST AFTER every condition is tested behind the passes and
      * in front of the step. In the end each item has its last value.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-AFTER-TEST-AFTER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  I PIC 9.
       01  J PIC 9.
       PROCEDURE DIVISION.
           PERFORM P-1 TEST AFTER VARYING I FROM 1 BY 1 UNTIL I = 2
               AFTER J FROM 1 BY 1 UNTIL J = 3.
           DISPLAY "BACK " I J.
           STOP RUN.
       P-1.
           DISPLAY "P-1 " I J.
