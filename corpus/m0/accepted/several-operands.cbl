      * Several operands are displayed one after another with nothing
      * between them; several statements may share one sentence.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M0-SEVERAL-OPERANDS.
       PROCEDURE DIVISION.
           DISPLAY "ONE" "TWO" "THREE".
           DISPLAY "A " 'B ' "C".
           DISPLAY "SPLIT"
                   " ACROSS"
                   " LINES".
           DISPLAY "FIRST" DISPLAY "SECOND"
           DISPLAY "THIRD".
           DISPLAY "  LEADING AND TRAILING SPACES  ".
           STOP RUN.
