      * A division keeps 38 decimal places, and more when the dividend
      * has more of them than the divisor. The rest is cut. So ROUNDED
      * cannot round 2 / 3 in 38 places, but it can for 2.0 / 3.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-DIVIDE-PRECISION.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  F PIC V9(38).
       01  A PIC 9     VALUE 2.
       01  B PIC 9V9   VALUE 2.
       01  C PIC 9V9   VALUE 3.
       PROCEDURE DIVISION.
           DIVIDE 2 BY 3 GIVING F ROUNDED.
           DISPLAY F.
           DIVIDE 2.0 BY 3 GIVING F ROUNDED.
           DISPLAY F.
           DIVIDE B BY C GIVING F ROUNDED.
           DISPLAY F.
           DIVIDE A BY C GIVING F ROUNDED.
           DISPLAY F.
           DIVIDE C INTO A.
           DISPLAY A.
           STOP RUN.
