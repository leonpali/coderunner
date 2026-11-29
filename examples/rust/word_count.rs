use std::collections::HashMap;
use std::io::Read;

fn main() {
    let mut input = String::new();
    std::io::stdin().read_to_string(&mut input).unwrap();

    let mut counts: HashMap<String, usize> = HashMap::new();
    for word in input.split_whitespace() {
        let word = word
            .trim_matches(|c: char| !c.is_alphanumeric())
            .to_lowercase();
        if !word.is_empty() {
            *counts.entry(word).or_default() += 1;
        }
    }

    println!("lines: {}", input.lines().count());
    println!("words: {}", counts.values().sum::<usize>());
    println!("unique words: {}", counts.len());

    let mut top: Vec<(&String, &usize)> = counts.iter().collect();
    top.sort_by(|a, b| b.1.cmp(a.1).then(a.0.cmp(b.0)));
    println!("most common:");
    for (word, count) in top.iter().take(5) {
        println!("  {count:>3}  {word}");
    }
}
