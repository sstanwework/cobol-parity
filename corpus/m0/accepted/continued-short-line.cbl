      * A line that ends before column 72 counts as filled up with
      * spaces, so a literal left open on it holds those spaces.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M0-CONTINUED-SHORT-LINE.
       PROCEDURE DIVISION.
           DISPLAY "AB
      -    "|".
           DISPLAY 'TWO SPACES ARE WRITTEN HERE  
      -    '|'.
           DISPLAY "FIRST
      -    "SECOND
      -    "THIRD".
           DISPLAY "
      -    "A LITERAL THAT OPENS AT THE END OF ITS LINE".
           DISPLAY "A DOUBLED DELIMITER ENDS THIS LINE""
      -    "|".
           STOP RUN.
