      * EXIT SECTION goes to the end of the section. The paragraphs in
      * front of the first section are a section without a name.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-EXIT-SECTION.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 9 VALUE 1.
       PROCEDURE DIVISION.
           DISPLAY "IN FRONT".
           IF N = 1 EXIT SECTION.
           DISPLAY "NOT SHOWN".
       P-1.
           DISPLAY "NOT SHOWN".
       S-1 SECTION.
           DISPLAY "S-1".
       P-2.
           DISPLAY "P-2".
           EXIT SECTION.
           DISPLAY "NOT SHOWN".
       P-3.
           DISPLAY "NOT SHOWN".
       S-2 SECTION.
           DISPLAY "S-2".
           EXIT SECTION.
       P-4.
           DISPLAY "NOT SHOWN".
