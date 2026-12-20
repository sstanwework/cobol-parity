      * EXIT alone does nothing, and that is why the run stays in the
      * EVALUATE if it is the last statement of a WHEN. The next WHEN is
      * tested, and WHEN OTHER runs too. Any other statement behind EXIT
      * makes a difference, and so does an END-IF.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-EVALUATE-EXIT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 1.
       PROCEDURE DIVISION.
           EVALUATE A
               WHEN 1 DISPLAY "ONE" EXIT
               WHEN 2 DISPLAY "TWO"
               WHEN 1 DISPLAY "ONE AGAIN"
               WHEN OTHER DISPLAY "OTHER"
           END-EVALUATE.
           EVALUATE A
               WHEN 1 EXIT
               WHEN OTHER DISPLAY "OTHER, ALTHOUGH 1 MATCHES"
           END-EVALUATE.
           EVALUATE A
               WHEN 1 ADD 1 TO A EXIT
               WHEN 1 DISPLAY "NOT ONE ANY MORE"
               WHEN 2 DISPLAY "TWO BY NOW"
           END-EVALUATE.
           EVALUATE A
               WHEN 2 EXIT CONTINUE
               WHEN OTHER DISPLAY "NOT SHOWN"
           END-EVALUATE.
           EVALUATE A
               WHEN 2 IF A = 2 EXIT END-IF
               WHEN OTHER DISPLAY "NOT SHOWN"
           END-EVALUATE.
           DISPLAY "THE END".
