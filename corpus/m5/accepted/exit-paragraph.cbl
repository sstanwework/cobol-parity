      * EXIT PARAGRAPH goes to the end of the paragraph. In front of the
      * first one, and in a section in front of its first one, it goes
      * on with that one.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-EXIT-PARAGRAPH.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 9 VALUE 1.
       PROCEDURE DIVISION.
           DISPLAY "IN FRONT".
           EXIT PARAGRAPH.
           DISPLAY "NOT SHOWN".
       P-1.
           DISPLAY "P-1".
           IF N = 1 EXIT PARAGRAPH END-IF.
           DISPLAY "NOT SHOWN".
       S-1 SECTION.
           DISPLAY "S-1" EXIT PARAGRAPH DISPLAY "NOT SHOWN".
       P-2.
           DISPLAY "P-2".
