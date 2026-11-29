// Upload both main.rs and shapes.rs together.
mod shapes;

use shapes::Shape;

fn main() {
    let shapes = [
        Shape::Circle { radius: 1.5 },
        Shape::Rectangle { width: 3.0, height: 4.0 },
        Shape::Triangle { a: 3.0, b: 4.0, c: 5.0 },
    ];

    for shape in &shapes {
        println!("{:<28} area {:>7.2}  perimeter {:>6.2}", shape.to_string(), shape.area(), shape.perimeter());
    }

    let total: f64 = shapes.iter().map(Shape::area).sum();
    println!("total area: {total:.2}");
}
