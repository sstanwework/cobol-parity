      * Inside a literal, a doubled delimiter stands for one delimiter,
      * and the other delimiter is an ordinary character.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M0-DOUBLED-QUOTES.
       PROCEDURE DIVISION.
           DISPLAY "SHE SAID ""YES"" TWICE".
           DISPLAY 'IT''S DONE'.
           DISPLAY "IT'S AN APOSTROPHE".
           DISPLAY 'A "QUOTED" WORD'.
           DISPLAY """".
           DISPLAY ''''.
           DISPLAY """STARTS AND ENDS WITH QUOTES""".
           DISPLAY 'TWO '''' APOSTROPHES'.
           STOP RUN.
