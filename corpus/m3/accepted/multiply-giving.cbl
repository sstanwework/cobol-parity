      * With GIVING both factors keep their values. Two factors of 38
      * digits give an exact product of 76 digits. The receiver gets
      * the last 38 of them.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-MULTIPLY-GIVING.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3)V99 VALUE -12.35.
       01  B PIC 9(3)     VALUE 20.
       01  C PIC S9(5)V9.
       01  D PIC S9(5)V9.
       01  N PIC 9(38)
               VALUE 12345678901234567890123456789012345678.
       01  F PIC V9(38)
               VALUE .99999999999999999999999999999999999999.
       01  P PIC 9(38).
       PROCEDURE DIVISION.
           MULTIPLY A BY B GIVING C.
           DISPLAY C.
           MULTIPLY A BY 1.1 GIVING C ROUNDED D.
           DISPLAY C " " D.
           MULTIPLY 2 BY 3 GIVING C END-MULTIPLY
           DISPLAY C.
           MULTIPLY N BY N GIVING P.
           DISPLAY P.
           MULTIPLY N BY F GIVING P.
           DISPLAY P.
           MULTIPLY F BY F GIVING F.
           DISPLAY F.
           STOP RUN.
