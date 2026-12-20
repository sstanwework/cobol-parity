      * There can be three times AFTER.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-VARYING-AFTER-THREE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  I PIC 9.
       01  J PIC 9.
       01  K PIC 9.
       01  L PIC 9.
       PROCEDURE DIVISION.
           PERFORM P-1 VARYING I FROM 1 BY 1 UNTIL I > 2
               AFTER J FROM 1 BY 1 UNTIL J > 2
               AFTER K FROM 3 BY 2 UNTIL K > 5
               AFTER L FROM 9 BY -1 UNTIL L < 8.
           DISPLAY "BACK " I J K L.
           STOP RUN.
       P-1.
           DISPLAY "P-1 " I J K L.
