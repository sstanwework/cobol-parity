      * A division by zero anywhere in the formula leaves every
      * receiver as it is, and is a size error. A value that is too
      * large on the way is none, if the result fits.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-COMPUTE-SIZE-ERROR.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3) VALUE 7.
       01  Z PIC S9(3) VALUE 0.
       01  R PIC S9(3) VALUE 1.
       01  S PIC S9(5) VALUE 2.
       PROCEDURE DIVISION.
           COMPUTE R S = A / Z + 1.
           DISPLAY R " " S.
           COMPUTE R S = 5 * (A - 1 / (Z * 2))
               ON SIZE ERROR DISPLAY "SIZE ERROR " R " " S
               NOT ON SIZE ERROR DISPLAY "NONE"
           END-COMPUTE.
           COMPUTE R S = A * 1000
               ON SIZE ERROR DISPLAY "SIZE ERROR " R " " S
           END-COMPUTE.
           COMPUTE R S = A * 100000000 / 10000000
               ON SIZE ERROR DISPLAY "SIZE ERROR " R " " S
               NOT ON SIZE ERROR DISPLAY "NONE " R " " S
           END-COMPUTE.
           COMPUTE R = A * -1000 - 1.
           DISPLAY R.
           STOP RUN.
