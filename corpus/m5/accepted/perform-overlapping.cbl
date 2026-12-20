      * Only the PERFORM that started last can end. The end of P-2
      * belongs to the first one, so the second one passes it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-OVERLAPPING.
       PROCEDURE DIVISION.
           PERFORM P-1 THRU P-2.
           DISPLAY "BACK".
           STOP RUN.
       P-1.
           DISPLAY "P-1".
           PERFORM P-2 THRU P-3.
           DISPLAY "BACK IN P-1".
       P-2.
           DISPLAY "P-2".
       P-3.
           DISPLAY "P-3".
