package com.niz;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.backends.headless.HeadlessApplication;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;

abstract class HeadlessTest {
    private static HeadlessApplication application;

    @BeforeAll
    static void startHeadless() {
        application = new HeadlessApplication(new ApplicationAdapter() {});
    }

    @AfterAll
    static void stopHeadless() {
        application.exit();
    }
}
