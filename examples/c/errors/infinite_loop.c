// Expected result: TIMEOUT (exit code 124) after the run time limit.
#include <stdio.h>

int main(void) {
    puts("Counting forever...");
    fflush(stdout);
    volatile unsigned long n = 0;
    for (;;) {
        n++;
    }
}
