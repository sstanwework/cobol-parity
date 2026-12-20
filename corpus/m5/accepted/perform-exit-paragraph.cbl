      * EXIT PARAGRAPH in a performed paragraph ends this pass of the
      * PERFORM. If another paragraph follows in the range, that one
      * runs.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-EXIT-PARAGRAPH.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 9 VALUE 0.
       PROCEDURE DIVISION.
           PERFORM P-1 3 TIMES.
           DISPLAY "BACK".
           PERFORM P-1 THRU P-2.
           STOP RUN.
       P-1.
           ADD 1 TO N.
           IF N = 2 OR 4 EXIT PARAGRAPH.
           DISPLAY "P-1 " N.
       P-2.
           DISPLAY "P-2".
