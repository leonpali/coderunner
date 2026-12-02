// Upload both Main.java and Shape.java together.
import java.util.List;

public class Main {
    public static void main(String[] args) {
        List<Shape> shapes = List.of(
                new Shape.Circle(1.5),
                new Shape.Rectangle(3, 4),
                new Shape.Triangle(3, 4, 5));

        for (Shape shape : shapes) {
            System.out.printf("%-34s area %7.2f  perimeter %6.2f%n", shape, shape.area(), shape.perimeter());
        }

        double total = shapes.stream().mapToDouble(Shape::area).sum();
        System.out.printf("total area: %.2f%n", total);
    }
}
