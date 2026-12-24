      * Two items that have the same name and lie in the same group,
      * one of them inside a FILLER. GnuCOBOL compiles this as long as
      * no statement uses the name.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-DUPLICATE-IN-FILLER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  A PIC X.
           05  FILLER.
               10  A PIC X.
       PROCEDURE DIVISION.
           DISPLAY G.
           STOP RUN.
