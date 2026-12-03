package com.niz;

import com.badlogic.ashley.core.EngineNiz;
import com.niz.observer.SubjectKeys;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SubjectKeysTest extends HeadlessTest {
    @Test
    void validatesExactNamesAndKeepsChannelsLocalToTheEngine() {
        EngineNiz engine = new EngineNiz(null);
        boolean release = Main.isRelease;
        try {
            Main.isRelease = false;
            assertSame(engine.getSubject(SubjectKeys.SCREEN), engine.getSubject(new String("screen")));
            assertNotSame(engine.getSubject(SubjectKeys.SCREEN), new EngineNiz(null).getSubject(SubjectKeys.SCREEN));
            assertThrows(IllegalArgumentException.class, () -> engine.getSubject("Screen"));
            assertThrows(IllegalArgumentException.class, () -> engine.getSubject(null));
            Main.isRelease = true;
            assertNotSame(engine.getSubject(SubjectKeys.SCREEN), engine.getSubject("Screen"));
        } finally {
            Main.isRelease = release;
        }
    }
}
