      * VARYING sets the item, tests, runs, and steps. In the end the
      * item has the first value for which the condition is true.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-VARYING.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  I PIC 99 VALUE 50.
       01  J PIC S9 VALUE 0.
       PROCEDURE DIVISION.
           PERFORM P-1 VARYING I FROM 1 BY 3 UNTIL I > 8.
           DISPLAY "BACK " I.
           PERFORM P-1 VARYING I FROM 5 BY 1 UNTIL I = 5.
           DISPLAY "BACK " I.
           PERFORM P-2 VARYING J FROM 2 BY -2 UNTIL J < -4.
           DISPLAY "BACK " J.
           PERFORM P-2 VARYING J FROM ZERO BY +1 UNTIL J > 0.
           DISPLAY "BACK " J.
           STOP RUN.
       P-1.
           DISPLAY "P-1 " I.
       P-2.
           DISPLAY "P-2 " J.
