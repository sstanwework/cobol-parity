      * If a WHEN ends with GO TO ... DEPENDING ON and there is no
      * paragraph with that number, the run does not leave the EVALUATE.
      * It tests the next WHEN, and WHEN OTHER runs too.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-EVALUATE-GO-TO-DEPENDING.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 1.
       01  N PIC 9 VALUE 3.
       PROCEDURE DIVISION.
       P-0.
           EVALUATE A
               WHEN 1
                   DISPLAY "ONE, WITH " N
                   GO TO P-1 P-2 DEPENDING ON N
               WHEN 2
                   DISPLAY "TWO"
               WHEN 1
                   DISPLAY "ONE AGAIN"
               WHEN OTHER
                   DISPLAY "OTHER"
           END-EVALUATE.
           EVALUATE A
               WHEN 1
                   GO TO P-1 P-2 DEPENDING ON N
               WHEN OTHER
                   DISPLAY "OTHER, ALTHOUGH 1 MATCHES"
           END-EVALUATE.
           EVALUATE A
               WHEN 1
                   GO TO P-1 P-2 DEPENDING ON N
                   DISPLAY "BEHIND GO TO"
               WHEN OTHER
                   DISPLAY "NOT SHOWN"
           END-EVALUATE.
           EVALUATE A
               WHEN 1
                   IF N > 0 GO TO P-1 P-2 DEPENDING ON N END-IF
               WHEN OTHER
                   DISPLAY "NOT SHOWN"
           END-EVALUATE.
           SUBTRACT 1 FROM N.
           GO TO P-0.
       P-1.
           DISPLAY "P-1".
           STOP RUN.
       P-2.
           DISPLAY "P-2".
