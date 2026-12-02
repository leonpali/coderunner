// Expected result: RUNTIME_ERROR (exit code 137) when the memory limit is hit.
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define BLOCK (10 * 1000 * 1000)

int main(void) {
    for (int mb = BLOCK / 1000000; ; mb += BLOCK / 1000000) {
        char *block = malloc(BLOCK);
        if (block == NULL) {
            puts("malloc failed");
            return 1;
        }
        // Pages only count against the limit once they're written to.
        memset(block, 1, BLOCK);
        printf("allocated %d MB\n", mb);
        fflush(stdout);
    }
}
