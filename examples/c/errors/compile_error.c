// Expected result: COMPILE_ERROR (exit code 100) with the compiler message.
#include <stdio.h>

int main(void) {
    int count = 3
    printf("%d\n", count);
    return 0;
}
