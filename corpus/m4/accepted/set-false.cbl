      * SET ... TO FALSE moves the value behind FALSE. It can be one of
      * those that make the condition true.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-SET-FALSE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X.
           88  YES      VALUE "Y" FALSE "N".
           88  MAYBE    VALUES ARE "M" "N" WHEN SET TO FALSE IS "M".
       01  B PIC S9(2).
           88  POSITIVE-B VALUE 1 THRU 99 FALSE IS -1.
       PROCEDURE DIVISION.
           SET YES TO TRUE. DISPLAY A.
           SET YES TO FALSE. DISPLAY A.
           IF MAYBE DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           SET MAYBE TO FALSE POSITIVE-B TO TRUE. DISPLAY A B.
           IF MAYBE DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           SET YES TO TRUE POSITIVE-B MAYBE TO FALSE. DISPLAY A B.
           STOP RUN.
