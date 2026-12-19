      * GnuCOBOL takes the figurative constant ZERO for a number. The
      * subset has numeric literals for that.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-ADD-ZERO-CONSTANT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3) VALUE 1.
       PROCEDURE DIVISION.
           ADD ZERO TO A.
           DISPLAY A.
           STOP RUN.
