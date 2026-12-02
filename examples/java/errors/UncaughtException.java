// Expected result: RUNTIME_ERROR (exit code 1) with the stack trace in stderr.
public class UncaughtException {
    public static void main(String[] args) {
        int[] values = {1, 2, 3};
        int divisor = values.length - 3;
        System.out.println(values[0] / divisor);
    }
}
