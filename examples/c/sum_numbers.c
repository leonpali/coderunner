#include <stdio.h>

int main(void) {
    double x, sum = 0, min = 0, max = 0;
    int count = 0;

    while (scanf("%lf", &x) == 1) {
        if (count == 0 || x < min) min = x;
        if (count == 0 || x > max) max = x;
        sum += x;
        count++;
    }

    if (count == 0) {
        puts("no numbers on stdin");
        return 0;
    }
    printf("count:   %d\n", count);
    printf("sum:     %g\n", sum);
    printf("average: %g\n", sum / count);
    printf("min:     %g\n", min);
    printf("max:     %g\n", max);
    return 0;
}
