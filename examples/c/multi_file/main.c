// Upload main.c, shapes.c and shapes.h together.
#include <stdio.h>

#include "shapes.h"

int main(void) {
    const struct shape shapes[] = {
        {CIRCLE, {1.5}},
        {RECTANGLE, {3.0, 4.0}},
        {TRIANGLE, {3.0, 4.0, 5.0}},
    };
    const int n = sizeof shapes / sizeof shapes[0];

    double total = 0;
    for (int i = 0; i < n; i++) {
        printf("%-10s area %7.2f  perimeter %6.2f\n",
               shape_name(&shapes[i]), shape_area(&shapes[i]), shape_perimeter(&shapes[i]));
        total += shape_area(&shapes[i]);
    }
    printf("total area: %.2f\n", total);
    return 0;
}
