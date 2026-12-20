      * GO TO goes on at the start of a paragraph or section, forwards
      * or backwards. TO can be left out. The statements behind it do
      * not run.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-GO-TO.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 9 VALUE 0.
       PROCEDURE DIVISION.
           GO TO P-2.
           DISPLAY "NOT SHOWN".
       P-1.
           ADD 1 TO N.
           DISPLAY "P-1 " N.
           IF N < 3 GO TO P-1 DISPLAY "NOT SHOWN" ELSE GO S-1.
       P-2.
           DISPLAY "P-2".
           ADD 9 TO N ON SIZE ERROR DISPLAY "NOT SHOWN"
               NOT ON SIZE ERROR MOVE 0 TO N GO TO P-1.
           DISPLAY "NOT SHOWN".
       S-1 SECTION.
           DISPLAY "S-1".
           STOP RUN.
