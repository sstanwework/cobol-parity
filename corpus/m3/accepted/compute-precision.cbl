      * A division keeps 38 decimal places, more when the dividend has
      * more of them than the divisor, and cuts the rest. So dividing
      * first can lose something that multiplying first does not. A
      * dividend of zero gives a zero without decimal places.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-COMPUTE-PRECISION.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3)  VALUE 10.
       01  B PIC 9(3)  VALUE 3.
       01  C PIC 9(3)  VALUE 3.
       01  D PIC 9V99  VALUE 2.
       01  Z PIC 9(3)  VALUE 0.
       01  N PIC 9(38)
               VALUE 99999999999999999999999999999999999999.
       01  R PIC 9(5).
       01  F PIC V9(38).
       01  L PIC 9(38).
       PROCEDURE DIVISION.
           COMPUTE R = (A / B) * C.
           DISPLAY R.
           COMPUTE R = A * C / B.
           DISPLAY R.
           COMPUTE R ROUNDED = (A / B) * C.
           DISPLAY R.
           COMPUTE L = (A / B) * N.
           DISPLAY L.
           COMPUTE L = N * N * N / N / N.
           DISPLAY L.
           COMPUTE F ROUNDED = 2 / B.
           DISPLAY F.
           COMPUTE F ROUNDED = D / B.
           DISPLAY F.
           COMPUTE F ROUNDED = (Z / 7 + 2) / B.
           DISPLAY F.
           COMPUTE F ROUNDED = (B / 3 + 1) / B.
           DISPLAY F.
           STOP RUN.
