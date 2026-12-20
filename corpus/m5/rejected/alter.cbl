      * ALTER changes where a GO TO goes.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-ALTER.
       PROCEDURE DIVISION.
           ALTER P-1 TO PROCEED TO P-3.
       P-1.
           GO TO P-2.
       P-2.
           DISPLAY "P-2".
       P-3.
           DISPLAY "P-3".
