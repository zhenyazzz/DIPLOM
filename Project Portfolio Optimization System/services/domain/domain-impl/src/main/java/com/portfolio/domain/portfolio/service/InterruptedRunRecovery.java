package com.portfolio.domain.portfolio.service;

import com.portfolio.domain.messaging.StaleRunMarker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class InterruptedRunRecovery implements ApplicationRunner {

    private final StaleRunMarker runs;

    @Override
    public void run(ApplicationArguments args) {
        int failed = runs.failInterrupted();
        if (failed > 0) {
            log.info("Marked {} interrupted optimization runs FAILED", failed);
        }
    }
}
