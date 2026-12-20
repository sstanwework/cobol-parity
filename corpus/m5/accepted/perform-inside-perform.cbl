      * A performed paragraph can perform others, also when the ranges
      * end with the same paragraph or lie in each other.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-INSIDE-PERFORM.
       PROCEDURE DIVISION.
           PERFORM P-1 THRU P-4.
           DISPLAY "BACK".
           STOP RUN.
       P-1.
           DISPLAY "P-1".
           PERFORM P-2 THRU P-4.
           DISPLAY "BACK IN P-1".
       P-2.
           DISPLAY "P-2".
           PERFORM P-3.
       P-3.
           DISPLAY "P-3".
       P-4.
           DISPLAY "P-4".
