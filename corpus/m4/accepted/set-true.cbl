      * SET moves the first value of each condition name to its item,
      * from left to right. The rules are those of MOVE, so the
      * condition can be false afterwards: the sign of -5 is lost in B,
      * and 1234 does not fit into C.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-SET-TRUE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(2).
           88  SEVEN-UP VALUE 7 THRU 9.
           88  LISTED   VALUE 4 2.
       01  B PIC 9(3).
           88  NEGATIVE-B VALUE -5.
       01  C PIC 9(3).
           88  LONG-C     VALUE 1234.
       01  D PIC X(3).
           88  SHORT-D    VALUE "AB".
           88  ZERO-D     VALUE ZERO.
       PROCEDURE DIVISION.
           SET SEVEN-UP TO TRUE. DISPLAY A.
           SET LISTED TO TRUE. DISPLAY A.
           SET LISTED SEVEN-UP SHORT-D TO TRUE. DISPLAY A D "|".
           SET ZERO-D TO TRUE. DISPLAY D "|".
           SET NEGATIVE-B LONG-C TO TRUE. DISPLAY B " " C.
           IF NEGATIVE-B DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF LONG-C DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           STOP RUN.
