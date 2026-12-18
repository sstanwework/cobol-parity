      * A usage written without the word USAGE is still a usage.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-USAGE-PACKED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(4) PACKED-DECIMAL.
       PROCEDURE DIVISION.
           DISPLAY A.
           STOP RUN.
