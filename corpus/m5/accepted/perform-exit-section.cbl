      * EXIT SECTION ends the PERFORM of a section. It jumps past the
      * end of the last paragraph, so a range that ends there goes on
      * into the next section.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-EXIT-SECTION.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 9 VALUE 0.
       PROCEDURE DIVISION.
           PERFORM S-1 2 TIMES.
           DISPLAY "BACK".
           PERFORM P-2.
           DISPLAY "NEVER HERE".
       S-1 SECTION.
           ADD 1 TO N.
           DISPLAY "S-1 " N.
           IF N = 1 EXIT SECTION.
       P-1.
           DISPLAY "P-1".
       P-2.
           DISPLAY "P-2 " N.
           ADD 1 TO N.
           IF N = 4 EXIT SECTION.
       S-2 SECTION.
           DISPLAY "S-2".
