      * A paragraph or section that ends goes on with the next one, also
      * if one of them is empty. The program ends behind the last one.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-FALL-THROUGH.
       PROCEDURE DIVISION.
           DISPLAY "IN FRONT".
       P-1.
           DISPLAY "P-1".
       P-2.
       P-3.
           DISPLAY "P-3".
       S-1 SECTION.
       S-2 SECTION.
           DISPLAY "S-2".
       P-4.
           DISPLAY "P-4".
       P-5.
