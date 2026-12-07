// Theory: knowledge/04-jvm/loading.md
// Theory: knowledge/04-jvm/bytecode.md
import api.Library;

public final class ClientProbe {
    static int callLibrary() { return Library.value(); }

    public static void main(String[] args) {
        System.out.println("value=" + callLibrary());
    }
}
