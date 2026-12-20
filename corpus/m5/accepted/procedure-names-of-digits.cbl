      * A section whose name is a number can qualify a paragraph whose
      * name is one as well.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PROCEDURE-NAMES-OF-DIGITS.
       PROCEDURE DIVISION.
           PERFORM 7 OF 42.
           PERFORM 7 IN 43.
           GO TO 1ST OF 2ND.
       42 SECTION.
       7.
           DISPLAY "7 OF 42".
       43 SECTION.
       7.
           DISPLAY "7 OF 43".
       2ND SECTION.
       1ST.
           DISPLAY "1ST OF 2ND".
