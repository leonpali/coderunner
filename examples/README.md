# Examples

Upload these on the web page (drag and drop or **Choose files**). Paste stdin into **Program input (stdin)**.

## Programs that succeed

| File | What it does | stdin |
|---|---|---|
| `rust/hello_world.rs` | Prints "Hello, world!" | – |
| `rust/fibonacci.rs` | Prints the first N Fibonacci numbers | optional N (default 20, max 185) |
| `rust/fizzbuzz.rs` | FizzBuzz from 1 to 30 | – |
| `rust/primes.rs` | Sieve of Eratosthenes, primes up to 200 | – |
| `rust/word_count.rs` | Line, word and top-5 word counts | any text |
| `rust/collatz.rs` | Longest Collatz sequence below one million | – |
| `rust/multi_file/` | Shapes with area and perimeter, split into a module | – |

For `multi_file`, upload `main.rs` and `shapes.rs` together.

## Programs that fail on purpose

| File | Status | Exit code |
|---|---|---|
| `rust/errors/compile_error.rs` | `COMPILE_ERROR` | 100 |
| `rust/errors/panic.rs` | `RUNTIME_ERROR` (division by zero) | 101 |
| `rust/errors/infinite_loop.rs` | `TIMEOUT` | 124 |
| `rust/errors/out_of_memory.rs` | `RUNTIME_ERROR` (killed at the memory limit) | 137 |

## C

Pick **C** on the page before uploading.

| File | What it does | stdin |
|---|---|---|
| `c/hello_world.c` | Prints "Hello, world!" | – |
| `c/sum_numbers.c` | Count, sum, average, min and max of numbers | numbers, e.g. `3 1.5 10 -2` |
| `c/multi_file/` | Shapes with area and perimeter, split into a `.c` file and a header | – |

For `multi_file`, upload `main.c`, `shapes.c` and `shapes.h` together.

| File | Status | Exit code |
|---|---|---|
| `c/errors/compile_error.c` | `COMPILE_ERROR` | 100 |
| `c/errors/segfault.c` | `RUNTIME_ERROR` (NULL pointer dereference) | 139 |
| `c/errors/infinite_loop.c` | `TIMEOUT` | 124 |
| `c/errors/out_of_memory.c` | `RUNTIME_ERROR` (killed at the memory limit) | 137 |

`hello.json` is a request body for the synchronous `POST /api/v1/run` endpoint.
