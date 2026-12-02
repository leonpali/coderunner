// Expected result: TIMEOUT (exit code 124) after the time limit.
public class InfiniteLoop {
    public static void main(String[] args) {
        long n = 0;
        while (true) {
            n++;
        }
    }
}
