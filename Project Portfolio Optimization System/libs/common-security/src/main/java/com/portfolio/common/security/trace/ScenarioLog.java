package com.portfolio.common.security.trace;

import org.slf4j.Logger;

public final class ScenarioLog {

    private ScenarioLog() {}

    public static void step(Logger log, String scenario, String step) {
        log.info("scenario={} step={}", scenario, step);
    }

    public static void step(Logger log, String scenario, String step, String detail) {
        log.info("scenario={} step={} detail={}", scenario, step, detail);
    }

    public static void failed(Logger log, String scenario, String step, String detail) {
        log.warn("scenario={} step={} failed detail={}", scenario, step, detail);
    }
}
