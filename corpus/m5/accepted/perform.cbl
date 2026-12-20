      * PERFORM runs a paragraph and comes back. When the run gets to
      * the same paragraph later, it goes on behind it as usual.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM.
       PROCEDURE DIVISION.
           DISPLAY "START".
           PERFORM P-2.
           PERFORM P-1
           PERFORM P-2
           DISPLAY "BACK".
       P-1.
           DISPLAY "P-1".
       P-2.
           DISPLAY "P-2".
