      * A redefinition of a table. GnuCOBOL warns and compiles it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-REDEFINES-OF-TABLE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  T PIC X(2) OCCURS 3.
           05  R REDEFINES T PIC X(2).
       PROCEDURE DIVISION.
           DISPLAY G.
           STOP RUN.
