      * A condition name qualified by its item, or by a group around
      * it, when the name alone stands for more than one.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-CONDITION-NAME-QUALIFIED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 5.
           88  N VALUE 5.
       01  G.
           05  B PIC 9 VALUE 6.
               88  N VALUE 7.
       PROCEDURE DIVISION.
           IF N OF A DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF N IN B DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF N OF B OF G DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           SET N OF G TO TRUE.
           IF N IN G DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           DISPLAY B.
           STOP RUN.
