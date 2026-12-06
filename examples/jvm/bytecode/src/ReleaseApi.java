// Theory: knowledge/04-jvm/bytecode.md
import java.util.List;

public final class ReleaseApi {
    static int first() { return List.of(67).getFirst(); }
    public static void main(String[] args) {
        System.out.println("api21=" + first());
    }
}
