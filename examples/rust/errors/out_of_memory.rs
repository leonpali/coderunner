// Expected result: RUNTIME_ERROR (exit code 137) when the memory limit is hit.
fn main() {
    let mut blocks: Vec<Vec<u8>> = Vec::new();
    loop {
        blocks.push(std::hint::black_box(vec![1u8; 10_000_000]));
        println!("allocated {} MB", blocks.len() * 10);
    }
}
