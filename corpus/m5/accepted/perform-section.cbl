      * PERFORM of a section runs all of its paragraphs. A paragraph in
      * it can be performed alone.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-SECTION.
       PROCEDURE DIVISION.
           PERFORM S-1.
           DISPLAY "BACK".
           PERFORM P-2 OF S-1.
           DISPLAY "BACK".
           PERFORM P-2 OF S-2
           STOP RUN.
       S-1 SECTION.
           DISPLAY "S-1".
       P-1.
           DISPLAY "P-1".
       P-2.
           DISPLAY "P-2".
       S-2 SECTION.
           DISPLAY "S-2".
       P-2.
           DISPLAY "P-2 OF S-2".
