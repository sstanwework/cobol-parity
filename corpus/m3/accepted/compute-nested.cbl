      * GnuCOBOL can hold 31 intermediate results at once. This
      * formula needs all of them. With one more it does not compile.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-COMPUTE-NESTED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3) VALUE 1.
       01  R PIC S9(9)V9.
       PROCEDURE DIVISION.
           COMPUTE R =
               A + ( A - ( A * ( A + ( A - ( A * (
               A + ( A - ( A * ( A + ( A - ( A * (
               A + ( A - ( A * ( A + ( A - ( A * (
               A + ( A - ( A * ( A + ( A - ( A * (
               A + ( A - ( A * ( A + ( A - ( A * (
               A + 0.5
               ) ) ) ) ) )
               ) ) ) ) ) )
               ) ) ) ) ) )
               ) ) ) ) ) )
               ) ) ) ) ) )
               .
           DISPLAY R.
           STOP RUN.
