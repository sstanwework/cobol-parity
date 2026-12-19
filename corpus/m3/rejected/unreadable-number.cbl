      * GnuCOBOL cannot read a number of 20 or more digits with a
      * hyphen in it. It goes on with the number that an earlier
      * calculation left behind, so this displays 777. Without the
      * first ADD it displays 0.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-UNREADABLE-NUMBER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(20) VALUE "1111111111-111111111".
       01  B PIC 9(20).
       PROCEDURE DIVISION.
           ADD 777 GIVING B.
           ADD A GIVING B.
           DISPLAY B.
           STOP RUN.
