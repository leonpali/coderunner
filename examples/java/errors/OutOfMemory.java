// Expected result: RUNTIME_ERROR (exit code 1) with java.lang.OutOfMemoryError.
// The heap is capped below the container limit, so the JVM fails before it is killed.
import java.util.ArrayList;
import java.util.List;

public class OutOfMemory {
    public static void main(String[] args) {
        List<byte[]> blocks = new ArrayList<>();
        while (true) {
            blocks.add(new byte[10_000_000]);
            System.out.println("allocated " + blocks.size() * 10 + " MB");
        }
    }
}
