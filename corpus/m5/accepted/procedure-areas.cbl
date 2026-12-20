      * Headers can start in area B, and statements in area A. Several
      * sentences can follow on the line of a header.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PROCEDURE-AREAS.
       PROCEDURE DIVISION.
       GO TO P-2.
           P-1. DISPLAY "P-1". DISPLAY "STILL P-1". GO TO S-1.
              P-2. DISPLAY "P-2".
       GO TO P-1.
                S-1 SECTION. DISPLAY "S-1".
       STOP RUN.
