// Expected result: RUNTIME_ERROR (exit code 139, SIGSEGV).
#include <stdio.h>
#include <stdlib.h>

struct node {
    int value;
    struct node *next;
};

int main(void) {
    struct node *list = NULL;
    for (int i = 1; i <= 3; i++) {
        struct node *n = malloc(sizeof *n);
        n->value = i;
        n->next = list;
        list = n;
    }

    for (struct node *n = list; n != NULL; n = n->next) {
        printf("%d\n", n->value);
    }
    fflush(stdout);

    // The list has three nodes, so the fourth is NULL.
    printf("fourth: %d\n", list->next->next->next->value);
    return 0;
}
