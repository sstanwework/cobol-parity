      * GO TO ... DEPENDING ON reads its number in 32 bits, so
      * 4294967298 counts as 2, and 4294967295 as -1.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-GO-TO-DEPENDING-LONG.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(10) VALUE 4294967298.
       01  B PIC 9(20) VALUE 18446744073709551617.
       01  C PIC S9(10) VALUE -4294967295.
       01  D PIC 9(10) VALUE 4294967295.
       01  E PIC 9(10)V9 VALUE 4294967297.9.
       PROCEDURE DIVISION.
           GO TO P-1 P-2 DEPENDING ON A.
           DISPLAY "A".
       P-1.
           DISPLAY "P-1".
       P-2.
           DISPLAY "P-2".
           GO TO Q-1 Q-2 DEPENDING ON B.
           DISPLAY "B".
       Q-1.
           DISPLAY "Q-1".
       Q-2.
           DISPLAY "Q-2".
           GO TO R-1 DEPENDING ON C.
           DISPLAY "C".
       R-1.
           DISPLAY "R-1".
           GO TO S-1 DEPENDING ON D.
           DISPLAY "D".
       S-1.
           GO TO T-1 DEPENDING ON E.
           DISPLAY "E".
       T-1.
           DISPLAY "T-1".
