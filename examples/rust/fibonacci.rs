use std::io::Read;

const DEFAULT_COUNT: usize = 20;
// Printing F(0)..F(N-1) also computes F(N+1), and F(186) is the largest that fits in a u128.
const MAX_COUNT: usize = 185;

fn fibonacci(count: usize) -> Vec<u128> {
    let mut numbers = Vec::with_capacity(count);
    let (mut current, mut next) = (0u128, 1u128);
    for _ in 0..count {
        numbers.push(current);
        (current, next) = (next, current + next);
    }
    numbers
}

fn main() {
    let mut input = String::new();
    std::io::stdin().read_to_string(&mut input).unwrap();

    let count = match input.trim() {
        "" => DEFAULT_COUNT,
        text => text.parse().expect("stdin must be a whole number"),
    };
    if count > MAX_COUNT {
        eprintln!("Count must be at most {MAX_COUNT}");
        std::process::exit(1);
    }

    for (i, n) in fibonacci(count).iter().enumerate() {
        println!("F({i}) = {n}");
    }
}
