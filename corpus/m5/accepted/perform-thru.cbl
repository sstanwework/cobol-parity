      * THRU and THROUGH run everything from one paragraph to the end of
      * another one, or of a section. Both can be the same.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-THRU.
       PROCEDURE DIVISION.
           PERFORM P-1 THRU P-3.
           DISPLAY "BACK".
           PERFORM P-2 THROUGH S-1.
           DISPLAY "BACK".
           PERFORM P-2 THRU P-2
           PERFORM S-1 THRU P-4
           STOP RUN.
       P-1.
           DISPLAY "P-1".
       P-2.
           DISPLAY "P-2".
       P-3.
           DISPLAY "P-3".
       S-1 SECTION.
           DISPLAY "S-1".
       P-4.
           DISPLAY "P-4".
       P-5.
           DISPLAY "P-5".
