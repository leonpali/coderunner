// Expected result: COMPILE_ERROR (exit code 100) with the compiler message.
fn main() {
    let count: u32 = "three";
    println!("{count}");
}
