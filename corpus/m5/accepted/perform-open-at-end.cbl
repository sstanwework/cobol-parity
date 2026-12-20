      * The program can end while a PERFORM is open, also by running
      * past the last paragraph.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-OPEN-AT-END.
       PROCEDURE DIVISION.
           PERFORM P-2 THRU P-1.
           DISPLAY "NEVER HERE".
       P-1.
           DISPLAY "P-1".
       P-2.
           DISPLAY "P-2".
