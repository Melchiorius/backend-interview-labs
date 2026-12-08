// Theory: knowledge/04-jvm/diagnostics.md
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import jdk.jfr.Event;
import jdk.jfr.FlightRecorder;
import jdk.jfr.Name;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;

public final class DiagnosticProbe {
    private static final String EVENT = "org.example.DiagProbe";

    @Name(EVENT)
    static final class ProbeEvent extends Event {
        int value;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private static void emit(int value) {
        ProbeEvent event = new ProbeEvent();
        event.value = value;
        check(event.isEnabled(), "event not enabled");
        check(event.shouldCommit(), "event should not commit");
        event.commit();
    }

    public static void main(String[] args) throws Exception {
        check(args.length == 0, "no external input accepted");
        check(FlightRecorder.isAvailable(), "JFR unavailable");
        System.err.println("JFR available=true");
        Path file = Path.of("probe.jfr");
        check(Files.notExists(file), "recording path already exists");
        try (Recording recording = new Recording()) {
            recording.enable(ProbeEvent.class).withoutThreshold().withoutStackTrace();
            recording.start();
            emit(67);
            emit(68);
            recording.stop();
            recording.dump(file);
        }
        check(Files.isRegularFile(file) && Files.size(file) > 0, "missing or empty recording");
        List<Integer> values = new ArrayList<>();
        try (RecordingFile reader = new RecordingFile(file)) {
            while (reader.hasMoreEvents()) {
                RecordedEvent event = reader.readEvent();
                if (EVENT.equals(event.getEventType().getName())) {
                    values.add(event.getInt("value"));
                }
            }
        }
        values.sort(Integer::compareTo);
        check(values.equals(List.of(67, 68)), "unexpected event values: " + values);
        System.err.println("API file=" + file + " bytes=" + Files.size(file)
                + " count=" + values.size() + " values=" + values);
        System.out.println("R01-API=" + values.get(0) + "," + values.get(1));
    }
}
