// Expected result: RUNTIME_ERROR (exit code 101) with the panic message.
fn average(values: &[i32]) -> i32 {
    values.iter().sum::<i32>() / values.len() as i32
}

fn main() {
    println!("average of [2, 4, 6] = {}", average(&[2, 4, 6]));
    println!("average of [] = {}", average(&[]));
}
