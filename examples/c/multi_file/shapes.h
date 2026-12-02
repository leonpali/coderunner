#ifndef SHAPES_H
#define SHAPES_H

enum shape_kind { CIRCLE, RECTANGLE, TRIANGLE };

struct shape {
    enum shape_kind kind;
    double dims[3]; // radius | width, height | three sides
};

const char *shape_name(const struct shape *s);
double shape_area(const struct shape *s);
double shape_perimeter(const struct shape *s);

#endif
