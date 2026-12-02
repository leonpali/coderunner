// Expected result: COMPILE_ERROR (exit code 100) with javac's message in stdout.
public class CompileError {
    public static void main(String[] args) {
        int answer = "forty-two";
        System.out.println(answer);
    }
}
