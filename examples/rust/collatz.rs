const LIMIT: u64 = 1_000_000;

fn collatz_length(mut n: u64, cache: &mut [u32]) -> u32 {
    let start = n;
    let mut steps = 0;
    while n != 1 {
        if n < cache.len() as u64 && cache[n as usize] != 0 {
            steps += cache[n as usize];
            break;
        }
        n = if n % 2 == 0 { n / 2 } else { 3 * n + 1 };
        steps += 1;
    }
    cache[start as usize] = steps;
    steps
}

fn main() {
    let mut cache = vec![0u32; LIMIT as usize];
    let (best_start, best_length) = (1..LIMIT)
        .map(|n| (n, collatz_length(n, &mut cache)))
        .max_by_key(|&(_, length)| length)
        .unwrap();
    println!("Longest Collatz sequence below {LIMIT}: starts at {best_start} with {best_length} steps");
}
