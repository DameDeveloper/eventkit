package dev.eventkit;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class EventSessionTest {
    @Test void ranksByPointsThenName() {
        var s = new EventSession(60);
        s.add("steve", 3); s.add("alex", 5); s.add("bob", 3); s.add("zero", 0);
        assertEquals(List.of(new EventSession.Entry("alex", 5), new EventSession.Entry("bob", 3),
                new EventSession.Entry("steve", 3)), s.top(5));
        assertEquals(2, s.top(2).size());
    }

    @Test void ticksDownAndEnds() {
        var s = new EventSession(2);
        assertFalse(s.tick());
        assertTrue(s.tick());
        assertTrue(s.tick());
        assertEquals(0, s.remaining());
    }

    @Test void parsesDurations() {
        assertEquals(90, EventSession.parseDuration("1m30s"));
        assertEquals(45, EventSession.parseDuration("45"));
        assertEquals(3600, EventSession.parseDuration("1h"));
        assertEquals(-1, EventSession.parseDuration("abc"));
        assertEquals(-1, EventSession.parseDuration("0"));
        assertEquals(-1, EventSession.parseDuration(""));
        assertEquals(-1, EventSession.parseDuration("999999999"));
        assertEquals("1:30", EventSession.format(90));
        assertEquals("1:00:05", EventSession.format(3605));
    }

    @Test void rejectsZeroLength() {
        assertThrows(IllegalArgumentException.class, () -> new EventSession(0));
    }
}
