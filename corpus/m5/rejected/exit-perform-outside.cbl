      * GnuCOBOL does not compile EXIT PERFORM in a paragraph, even if a
      * PERFORM runs it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-EXIT-PERFORM-OUTSIDE.
       PROCEDURE DIVISION.
           PERFORM P-1 2 TIMES.
           STOP RUN.
       P-1.
           DISPLAY "P-1".
           EXIT PERFORM.
