      * The condition is tested before each pass, so there can be none.
      * TEST BEFORE says the same.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-UNTIL.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 9 VALUE 0.
       PROCEDURE DIVISION.
           PERFORM P-1 UNTIL N > 2.
           DISPLAY "BACK " N.
           PERFORM P-1 UNTIL N > 2 OR < 1.
           PERFORM P-1 TEST BEFORE UNTIL N = 5.
           PERFORM P-1 WITH TEST BEFORE UNTIL N NUMERIC.
           STOP RUN.
       P-1.
           ADD 1 TO N.
           DISPLAY "P-1 " N.
