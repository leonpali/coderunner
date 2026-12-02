#include <math.h>

#include "shapes.h"

const char *shape_name(const struct shape *s) {
    switch (s->kind) {
    case CIRCLE: return "Circle";
    case RECTANGLE: return "Rectangle";
    case TRIANGLE: return "Triangle";
    }
    return "?";
}

double shape_area(const struct shape *s) {
    const double *d = s->dims;
    switch (s->kind) {
    case CIRCLE: return M_PI * d[0] * d[0];
    case RECTANGLE: return d[0] * d[1];
    case TRIANGLE: {
        // Heron's formula
        double p = (d[0] + d[1] + d[2]) / 2;
        return sqrt(p * (p - d[0]) * (p - d[1]) * (p - d[2]));
    }
    }
    return 0;
}

double shape_perimeter(const struct shape *s) {
    const double *d = s->dims;
    switch (s->kind) {
    case CIRCLE: return 2 * M_PI * d[0];
    case RECTANGLE: return 2 * (d[0] + d[1]);
    case TRIANGLE: return d[0] + d[1] + d[2];
    }
    return 0;
}
