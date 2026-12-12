package cn.tolim.righthand.plugin.video;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.plugin.PluginErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class FfmpegRunner {

    private static final int READ_BUFFER_BYTES = 8192;
    private static final int RETAINED_DIAGNOSTIC_BYTES = 4096;
    private static final Logger log = LoggerFactory.getLogger(FfmpegRunner.class);

    private final Supplier<Path> executableSource;
    private final Duration timeout;
    private final Consumer<List<String>> commandObserver;
    private volatile Path executable;

    public FfmpegRunner(Path executable, Duration timeout) {
        this(executable, timeout, command -> {
        });
    }

    public FfmpegRunner(Path executable, Duration timeout, Consumer<List<String>> commandObserver) {
        Path required = Validate.notNull(executable, "executable").toAbsolutePath().normalize();
        Validate.isTrue(Files.isRegularFile(required) && Files.isExecutable(required),
                PluginErrorCode.VIDEO_COMPOSITION_EXECUTABLE_UNAVAILABLE, required);
        this.executableSource = () -> required;
        this.executable = required;
        this.timeout = requireTimeout(timeout);
        this.commandObserver = Validate.notNull(commandObserver, "commandObserver");
    }

    private FfmpegRunner(Supplier<Path> executableSource, Duration timeout,
                         Consumer<List<String>> commandObserver) {
        this.executableSource = Validate.notNull(executableSource, "executableSource");
        this.timeout = requireTimeout(timeout);
        this.commandObserver = Validate.notNull(commandObserver, "commandObserver");
    }

    public static FfmpegRunner deferred(String configuredPath, Duration timeout) {
        Validate.notBlank(configuredPath, "ffmpegPath");
        return new FfmpegRunner(() -> FfmpegExecutable.resolve(configuredPath), timeout, command -> {
        });
    }

    public Duration timeout() {
        return timeout;
    }

    public Outcome run(List<String> arguments, Path workingDirectory) {
        Validate.notNull(arguments, "arguments");
        Validate.notNull(workingDirectory, "workingDirectory");
        Path resolved = resolvedExecutable();
        List<String> command = new ArrayList<>(arguments.size() + 1);
        command.add(resolved.toString());
        command.addAll(arguments);
        commandObserver.accept(List.copyOf(command));
        Process process;
        try {
            process = new ProcessBuilder(command)
                    .directory(workingDirectory.toFile())
                    .start();
        } catch (IOException exception) {
            throw new BizException(PluginErrorCode.VIDEO_COMPOSITION_EXECUTABLE_UNAVAILABLE, exception, resolved);
        }
        consume(process.getInputStream());
        FutureTask<String> stderr = consume(process.getErrorStream());
        try {
            process.getOutputStream().close();
            boolean exited = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!exited) {
                process.destroyForcibly();
                process.waitFor();
            }
            String diagnostics = stderr.get();
            Outcome outcome = new Outcome(exited ? process.exitValue() : -1, !exited);
            if (outcome.exitCode() != 0) {
                log.debug("ffmpeg finished exitCode={} timedOut={} diagnostics={}", outcome.exitCode(),
                        outcome.timedOut(), diagnostics);
            }
            return outcome;
        } catch (InterruptedException interrupted) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, interrupted);
        } catch (ExecutionException failedRead) {
            process.destroyForcibly();
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, failedRead.getCause());
        } catch (IOException exception) {
            process.destroyForcibly();
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private Path resolvedExecutable() {
        Path current = executable;
        if (current == null) {
            current = executableSource.get();
            executable = current;
        }
        return current;
    }

    private static Duration requireTimeout(Duration timeout) {
        Validate.notNull(timeout, "timeout");
        Validate.isTrue(!timeout.isZero() && !timeout.isNegative(), CommunalErrorCode.INVALID_ARGUMENT,
                "videoTimeout");
        return timeout;
    }

    private static FutureTask<String> consume(InputStream stream) {
        FutureTask<String> task = new FutureTask<>(() -> drain(stream));
        Thread.ofVirtual().start(task);
        return task;
    }

    private static String drain(InputStream stream) throws IOException {
        byte[] buffer = new byte[READ_BUFFER_BYTES];
        ByteArrayOutputStream retained = new ByteArrayOutputStream();
        int read;
        while ((read = stream.read(buffer)) != -1) {
            int remaining = RETAINED_DIAGNOSTIC_BYTES - retained.size();
            if (remaining > 0) {
                retained.write(buffer, 0, Math.min(read, remaining));
            }
        }
        return retained.toString(StandardCharsets.UTF_8);
    }

    public record Outcome(int exitCode, boolean timedOut) {
    }
}
