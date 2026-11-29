const LIMIT: usize = 200;

fn primes_up_to(limit: usize) -> Vec<usize> {
    let mut is_prime = vec![true; limit + 1];
    is_prime[0] = false;
    if limit >= 1 {
        is_prime[1] = false;
    }
    let mut n = 2;
    while n * n <= limit {
        if is_prime[n] {
            for multiple in (n * n..=limit).step_by(n) {
                is_prime[multiple] = false;
            }
        }
        n += 1;
    }
    (0..=limit).filter(|&i| is_prime[i]).collect()
}

fn main() {
    let primes = primes_up_to(LIMIT);
    println!("{} primes up to {LIMIT}:", primes.len());
    for row in primes.chunks(10) {
        let line: Vec<String> = row.iter().map(|p| format!("{p:>4}")).collect();
        println!("{}", line.join(""));
    }
}
