      * EXIT in front of a PERFORM statement would be EXIT PERFORM. With
      * a period or a CONTINUE between them it is not.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-EXIT-BEFORE-PERFORM.
       PROCEDURE DIVISION.
           PERFORM 2 TIMES
               DISPLAY "ONE"
               EXIT CONTINUE
               PERFORM P-1
               EXIT PERFORM
               DISPLAY "NEVER"
           END-PERFORM
           EXIT.
           PERFORM P-1.
           STOP RUN.
       P-1.
           DISPLAY "P-1".
