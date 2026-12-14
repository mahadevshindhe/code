package com.architect.plugin;

import org.apache.maven.model.Dependency;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;

import java.util.List;

@Mojo(
    name = "audit-architecture",
    defaultPhase = LifecyclePhase.VERIFY,
    requiresDependencyResolution = ResolutionScope.COMPILE,
    threadSafe = true
)
public class ArchitectureAuditMojo extends AbstractMojo {

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    private MavenProject project;

    @Parameter(property = "arch.allowSnapshotsInRelease", defaultValue = "false")
    private boolean allowSnapshotsInRelease;

    @Parameter(property = "arch.maxDirectDependencies", defaultValue = "25")
    private int maxDirectDependencies;

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        List<Dependency> dependencies = project.getDependencies();
        getLog().info("Auditing module [" + project.getArtifactId() + "] with "
                + dependencies.size() + " direct dependencies.");

        if (dependencies.size() > maxDirectDependencies) {
            throw new MojoFailureException("Architectural Coupling Violation in " + project.getArtifactId()
                    + ": Found " + dependencies.size() + " direct dependencies (max allowed: "
                    + maxDirectDependencies + "). Refactor into cohesive domain modules.");
        }

        boolean isReleaseArtifact = !project.getVersion().endsWith("-SNAPSHOT");
        if (isReleaseArtifact && !allowSnapshotsInRelease) {
            for (Dependency dep : dependencies) {
                if (dep.getVersion() != null && dep.getVersion().endsWith("-SNAPSHOT")) {
                    throw new MojoFailureException("Release Integrity Violation: Release artifact "
                            + project.getVersion() + " cannot depend on SNAPSHOT dependency "
                            + dep.getGroupId() + ":" + dep.getArtifactId() + ":" + dep.getVersion());
                }
            }
        }
        getLog().info("Architecture audit passed for " + project.getArtifactId());
    }
}
