      * EXIT alone does nothing, wherever it stands.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-EXIT.
       PROCEDURE DIVISION.
       P-1.
           EXIT.
       P-2.
           DISPLAY "P-2" EXIT DISPLAY "STILL P-2".
           EXIT EXIT.
           DISPLAY "AND STILL P-2".
