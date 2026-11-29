// Expected result: TIMEOUT (exit code 124) after the run time limit.
fn main() {
    println!("Counting forever...");
    let mut n: u64 = 0;
    loop {
        n = std::hint::black_box(n.wrapping_add(1));
    }
}
