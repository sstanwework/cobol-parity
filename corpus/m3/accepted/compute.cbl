      * Multiplication and division come before addition and
      * subtraction, and the same rank goes from left to right. A sign
      * in front counts for the next operand alone.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-COMPUTE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3) VALUE 7.
       01  B PIC S9(3) VALUE -3.
       01  C PIC S9V9  VALUE 2.5.
       01  R PIC S9(5)V99.
       01  S PIC S9(5).
       PROCEDURE DIVISION.
           COMPUTE R = A + B * C.
           DISPLAY R.
           COMPUTE R = (A + B) * C.
           DISPLAY R.
           COMPUTE R = A - B - C.
           DISPLAY R.
           COMPUTE R = A - (B - C).
           DISPLAY R.
           COMPUTE R = A / C / B * 10.
           DISPLAY R.
           COMPUTE R = - A + B * - C.
           DISPLAY R.
           COMPUTE R = A - - B.
           DISPLAY R.
           COMPUTE R = - (- (A - 10) * + C).
           DISPLAY R.
           COMPUTE R S ROUNDED A = A / 2 + 0.25 END-COMPUTE
           DISPLAY R " " S " " A.
           COMPUTE R = B.
           DISPLAY R.
           COMPUTE R = -5.125.
           DISPLAY R.
           STOP RUN.
