package com.architect.extension;

import org.apache.maven.AbstractMavenLifecycleParticipant;
import org.apache.maven.MavenExecutionException;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.project.MavenProject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.inject.Named;
import javax.inject.Singleton;
import java.time.Duration;
import java.time.Instant;

@Named("reactor-telemetry")
@Singleton
public class ReactorTelemetryExtension extends AbstractMavenLifecycleParticipant {

    private static final Logger LOG = LoggerFactory.getLogger(ReactorTelemetryExtension.class);
    private Instant reactorStart;

    @Override
    public void afterProjectsRead(MavenSession session) throws MavenExecutionException {
        reactorStart = Instant.now();
        LOG.info("[Architect Extension] Reactor initialized with {} modules. Parallel threads: {}",
                session.getProjects().size(),
                session.getRequest().getDegreeOfConcurrency());

        // Inject standardized corporate property across all reactor projects dynamically
        for (MavenProject project : session.getProjects()) {
            project.getProperties().setProperty("enterprise.governance.verified", "true");
        }
    }

    @Override
    public void afterSessionEnd(MavenSession session) throws MavenExecutionException {
        if (reactorStart != null) {
            long elapsedMs = Duration.between(reactorStart, Instant.now()).toMillis();
            boolean failed = session.getResult().hasExceptions();
            LOG.info("[Architect Extension] Reactor finished in {} ms | Status: {}",
                    elapsedMs, failed ? "FAILED" : "SUCCESS");
        }
    }
}
