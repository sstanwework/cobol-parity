      * Condition names on a group, which compare its bytes as text,
      * and on items inside groups.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-CONDITION-NAMES-IN-GROUPS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  H.
           88  H-NUMBER VALUE 12.
           88  H-TEXT VALUE "AB" "CD" THRU "CF".
           05  HA PIC X(2) VALUE "12".
               88  HA-TEXT VALUE "12".
       01  G.
           05  N PIC 9(3) VALUE 5.
               88  SMALL VALUE 1 THRU 9.
               88  LARGE VALUE 100 THRU 999 FALSE 0.
       PROCEDURE DIVISION.
           IF H-NUMBER DISPLAY "H-NUMBER" END-IF.
           IF HA-TEXT DISPLAY "HA-TEXT" END-IF.
           SET H-TEXT TO TRUE.
           DISPLAY "[" H "]".
           MOVE "CE" TO H.
           IF H-TEXT DISPLAY "H-TEXT" END-IF.
           IF SMALL DISPLAY "SMALL" END-IF.
           SET LARGE TO TRUE.
           DISPLAY N.
           SET LARGE TO FALSE.
           IF NOT LARGE AND NOT SMALL DISPLAY "NEITHER " N END-IF.
           STOP RUN.
