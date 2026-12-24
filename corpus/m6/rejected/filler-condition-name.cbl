      * A condition name on a FILLER item. GnuCOBOL compiles it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-FILLER-CONDITION-NAME.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  FILLER PIC X VALUE "A".
               88  F VALUE "A".
       PROCEDURE DIVISION.
           IF F DISPLAY "F" END-IF.
           STOP RUN.
