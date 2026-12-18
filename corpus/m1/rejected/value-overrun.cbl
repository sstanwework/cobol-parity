      * GnuCOBOL writes all twelve spaces and so runs over the end of
      * the two-byte item. Here that hits RETURN-CODE, and the program
      * ends with exit code 32.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-VALUE-OVERRUN.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(2) VALUE "            ".
       PROCEDURE DIVISION.
           MOVE "AB" TO A.
           DISPLAY A.
           STOP RUN.
