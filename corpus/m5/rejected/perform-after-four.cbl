      * GnuCOBOL allows more AFTER phrases. The subset ends at three.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-AFTER-FOUR.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9.
       01  B PIC 9.
       01  C PIC 9.
       01  D PIC 9.
       01  E PIC 9.
       PROCEDURE DIVISION.
           PERFORM P-1 VARYING A FROM 1 BY 1 UNTIL A > 1
               AFTER B FROM 1 BY 1 UNTIL B > 1
               AFTER C FROM 1 BY 1 UNTIL C > 1
               AFTER D FROM 1 BY 1 UNTIL D > 1
               AFTER E FROM 1 BY 1 UNTIL E > 2.
           STOP RUN.
       P-1.
           DISPLAY A B C D E.
