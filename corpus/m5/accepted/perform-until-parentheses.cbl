      * A condition can start with a parenthesis, behind UNTIL as well
      * as behind an IF that is the first statement of an inline
      * PERFORM.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-UNTIL-PARENTHESES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  I PIC 9 VALUE 0.
       01  J PIC 9 VALUE 0.
       PROCEDURE DIVISION.
           PERFORM UNTIL (I = 3 OR I = 5) AND J = 1
               ADD 1 TO I
               IF I = 4
                   MOVE 1 TO J
               END-IF
               DISPLAY I J
           END-PERFORM.
           PERFORM
               IF (I + J) * 2 = 12
                   DISPLAY "TWELVE"
               END-IF
           END-PERFORM.
           PERFORM P-1 WITH TEST AFTER UNTIL (I - 2) * 3 > 8.
           PERFORM P-1 VARYING I FROM 1 BY 1 UNTIL (I > 2)
               AFTER J FROM 1 BY 1 UNTIL (J + I) > 3.
           STOP RUN.
       P-1.
           DISPLAY "P-1 " I J.
