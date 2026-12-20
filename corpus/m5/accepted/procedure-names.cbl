      * Names of paragraphs and sections can have 63 characters, start
      * with a digit or hold nothing but digits, where 7 and 07 are not
      * the same. Case does not matter. The name of the program and
      * words such as MAX can be used.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PROCEDURE-NAMES.
       PROCEDURE DIVISION.
           GO TO
       a-23456789-123456789-123456789-123456789-123456789-123456789-12.
       7.
           DISPLAY "7".
           GO TO MAX.
       07.
           DISPLAY "07".
           GO TO 7.
       1ST-ONE.
           DISPLAY "1ST-ONE".
           GO TO 07.
       A-23456789-123456789-123456789-123456789-123456789-123456789-12.
           DISPLAY "LONG".
           GO TO 1st-one.
       Max SECTION.
           DISPLAY "MAX".
           GO TO m5-Procedure-Names.
       99 SECTION.
           DISPLAY "99".
           STOP RUN.
       M5-PROCEDURE-NAMES.
           DISPLAY "PROGRAM NAME".
           GO TO 99.
