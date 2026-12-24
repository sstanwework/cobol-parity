      * REDEFINES behind another clause. GnuCOBOL warns and compiles
      * it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-REDEFINES-AFTER-CLAUSE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(2) VALUE "AB".
       01  B PIC X(2) REDEFINES A.
       PROCEDURE DIVISION.
           DISPLAY B.
           STOP RUN.
