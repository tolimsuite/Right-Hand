package cn.tolim.righthand.communal.storage;

import cn.tolim.righthand.support.i18n.Messages;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.security.*;
import java.util.*;

public final class LocalStorageMigration {
    private LocalStorageMigration() {}

    public static Path validateRoot(String value) throws IOException {
        if (value == null || value.isBlank())
            throw new IOException(Messages.get("error.communal.storage.local_storage_migration.1"));
        Path path = Path.of(value).normalize();
        if (!path.isAbsolute() || path.getParent() == null)
            throw new IOException(Messages.get("error.communal.storage.local_storage_migration.2"));
        for (Path at = path; at != null; at = at.getParent()) {
            if (Files.exists(at, LinkOption.NOFOLLOW_LINKS)) {
                BasicFileAttributes attributes =
                        Files.readAttributes(at, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                if (attributes.isSymbolicLink() || attributes.isOther())
                    throw new IOException(Messages.get("error.communal.storage.local_storage_migration.3"));
            }
        }
        for (String forbidden : List.of("/etc", "/proc", "/sys", "/dev", "/bin", "/sbin", "/usr"))
            if (path.startsWith(Path.of(forbidden)))
                throw new IOException(Messages.get("error.communal.storage.local_storage_migration.4"));
        String systemRoot = System.getenv("SystemRoot");
        if (systemRoot != null
                && path.startsWith(Path.of(systemRoot).toAbsolutePath().normalize()))
            throw new IOException(Messages.get("error.communal.storage.local_storage_migration.4"));
        return path;
    }

    public static void preflight(Path target, Collection<Path> sources) throws IOException {
        validateRoot(target.toString());
        for (Path source : sources) {
            Path old = source.toAbsolutePath().normalize();
            if (target.startsWith(old) || old.startsWith(target))
                throw new IOException(Messages.get("error.communal.storage.local_storage_migration.5"));
        }
        Files.createDirectories(target);
        try (var entries = Files.list(target)) {
            if (entries.findAny().isPresent())
                throw new IOException(Messages.get("error.communal.storage.local_storage_migration.6"));
        }
        long[] required = {0};
        for (Path source : sources)
            if (Files.exists(source, LinkOption.NOFOLLOW_LINKS))
                Files.walkFileTree(source, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                        if (!attrs.isRegularFile() || Files.isSymbolicLink(file))
                            throw new IOException(Messages.get("error.communal.storage.local_storage_migration.7"));
                        required[0] = Math.addExact(required[0], attrs.size());
                        return FileVisitResult.CONTINUE;
                    }
                });
        if (required[0] > Files.getFileStore(target).getUsableSpace())
            throw new IOException(Messages.get("error.communal.storage.local_storage_migration.8"));
        Path probe = Files.createTempFile(target, ".right-hand-write-check-", ".tmp");
        try (FileChannel channel = FileChannel.open(probe, StandardOpenOption.WRITE)) {
            channel.write(java.nio.ByteBuffer.wrap(new byte[] {65, 73, 68}));
            channel.force(true);
        } finally {
            Files.deleteIfExists(probe);
        }
    }

    public static long migrate(Path target, LinkedHashMap<Path, Path> sources) throws IOException {
        validateRoot(target.toString());
        for (Path source : sources.keySet()) {
            Path old = source.toAbsolutePath().normalize();
            if (target.startsWith(old) || old.startsWith(target))
                throw new IOException(Messages.get("error.communal.storage.local_storage_migration.9"));
        }
        Path privateRoot = target.resolve("private"), marker = privateRoot.resolve(".right-hand-storage.properties");
        if (Files.exists(marker, LinkOption.NOFOLLOW_LINKS)) {
            if (Files.isSymbolicLink(marker))
                throw new IOException(Messages.get("error.communal.storage.local_storage_migration.10"));
            Properties done = new Properties();
            try (var in = Files.newInputStream(marker)) {
                done.load(in);
            }
            if (!target.toString().equals(done.getProperty("root")))
                throw new IOException(Messages.get("error.communal.storage.local_storage_migration.11"));
            return Long.parseLong(done.getProperty("files", "0"));
        }
        Path pending = privateRoot.resolve(".right-hand-storage.pending");
        Properties plan = new Properties();
        if (!Files.exists(pending, LinkOption.NOFOLLOW_LINKS)) {
            preflight(target, sources.keySet());
            Files.createDirectories(privateRoot);
            makePrivate(privateRoot);
            plan.setProperty("root", target.toString());
            plan.setProperty("sources", sources.toString());
            plan.setProperty("stagingId", UUID.randomUUID().toString().replace("-", ""));
            writeState(pending, plan);
        } else {
            if (Files.isSymbolicLink(pending))
                throw new IOException(Messages.get("error.communal.storage.local_storage_migration.10"));
            try (var in = Files.newInputStream(pending)) {
                plan.load(in);
            }
            if (!target.toString().equals(plan.getProperty("root"))
                    || !sources.toString().equals(plan.getProperty("sources")))
                throw new IOException(Messages.get("error.communal.storage.local_storage_migration.12"));
        }
        String stagingId = plan.getProperty("stagingId", "");
        if (!stagingId.matches("[a-f0-9]{32}"))
            throw new IOException(Messages.get("error.communal.storage.local_storage_migration.13"));
        Path staging = privateRoot.resolve(".right-hand-migrate-" + stagingId);
        validateRoot(staging.toString());
        Files.createDirectories(staging);
        makePrivate(staging);
        try (var partials = Files.newDirectoryStream(staging)) {
            for (Path partial : partials) {
                if (!Files.isRegularFile(partial, LinkOption.NOFOLLOW_LINKS)
                        || Files.isSymbolicLink(partial)
                        || !partial.getFileName().toString().matches("[.]part-[A-Za-z0-9_-]+[.]tmp"))
                    throw new IOException(Messages.get("error.communal.storage.local_storage_migration.14"));
                Files.delete(partial);
            }
        }
        long[] count = {0};
        for (var mapping : sources.entrySet()) {
            Path source = mapping.getKey().toAbsolutePath().normalize(),
                    destination = mapping.getValue().normalize();
            if (!destination.startsWith(target))
                throw new IOException(Messages.get("error.communal.storage.local_storage_migration.15"));
            if (!Files.exists(source, LinkOption.NOFOLLOW_LINKS)) continue;
            Files.walkFileTree(source, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                    if (Files.isSymbolicLink(dir))
                        throw new IOException(Messages.get("error.communal.storage.local_storage_migration.16"));
                    Path to = destination.resolve(source.relativize(dir));
                    validateRoot(to.toString());
                    Files.createDirectories(to);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException failure) throws IOException {
                    if (failure != null) throw failure;
                    forceDirectory(destination.resolve(source.relativize(dir)));
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    if (!attrs.isRegularFile() || Files.isSymbolicLink(file))
                        throw new IOException(Messages.get("error.communal.storage.local_storage_migration.17"));
                    Path relative = source.relativize(file);
                    if (relative.getNameCount() == 1
                            && Set.of(".right-hand-storage.properties", ".right-hand-storage.pending")
                                    .contains(relative.toString())) return FileVisitResult.CONTINUE;
                    Path to = destination.resolve(source.relativize(file));
                    if (Files.exists(to, LinkOption.NOFOLLOW_LINKS)) {
                        if (Files.isSymbolicLink(to) || !Arrays.equals(digest(file), digest(to)))
                            throw new IOException(Messages.get("error.communal.storage.local_storage_migration.18"));
                    } else {
                        Path temp = Files.createTempFile(staging, ".part-", ".tmp");
                        try {
                            Files.copy(file, temp, StandardCopyOption.REPLACE_EXISTING);
                            if (!Arrays.equals(digest(file), digest(temp)))
                                throw new IOException(
                                        Messages.get("error.communal.storage.local_storage_migration.19"));
                            try (var channel = FileChannel.open(temp, StandardOpenOption.WRITE)) {
                                channel.force(true);
                            }
                            Files.move(temp, to, StandardCopyOption.ATOMIC_MOVE);
                        } finally {
                            Files.deleteIfExists(temp);
                        }
                    }
                    count[0]++;
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        Files.createDirectories(target.resolve("public"));
        Files.createDirectories(privateRoot);
        makePrivate(privateRoot);
        Files.delete(staging);
        Properties done = new Properties();
        done.setProperty("root", target.toString());
        done.setProperty("files", Long.toString(count[0]));
        writeState(marker, done);
        Files.delete(pending);
        return count[0];
    }

    private static byte[] digest(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (var in = Files.newInputStream(file)) {
                byte[] buffer = new byte[65536];
                for (int n; (n = in.read(buffer)) != -1; ) digest.update(buffer, 0, n);
            }
            return digest.digest();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static void writeState(Path target, Properties state) throws IOException {
        Path temporary = Files.createTempFile(target.getParent(), ".right-hand-state-", ".tmp");
        try {
            try (var output = Files.newOutputStream(temporary, StandardOpenOption.WRITE)) {
                state.store(output, "RightHand local storage migration");
            }
            try (var channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
            forceDirectory(target.getParent());
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static void makePrivate(Path path) throws IOException {
        if (Files.getFileStore(path).supportsFileAttributeView("posix"))
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rwx------"));
    }

    private static void forceDirectory(Path path) throws IOException {
        if (!System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("windows"))
            try (var channel = FileChannel.open(path, StandardOpenOption.READ)) {
                channel.force(true);
            }
    }
}
