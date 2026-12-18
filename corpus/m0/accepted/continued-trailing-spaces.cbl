      * Spaces between the text and column 72 belong to a continued
      * literal. Spaces from column 73 on do not.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M0-CONTINUED-SPACES.
       PROCEDURE DIVISION.
           DISPLAY "FILLED UP TO COLUMN 72                              
      -    "|".
           DISPLAY "ONE SPACE IN COLUMN 72 ----------------------------- 
      -    "|".
           DISPLAY "THE SECOND LINE IS FILLED UP TOO                    
      -    "SECOND                                                      
      -    "|".
           DISPLAY "FILLED UP TO COLUMN 80                                      
      -    "|".
           STOP RUN.
